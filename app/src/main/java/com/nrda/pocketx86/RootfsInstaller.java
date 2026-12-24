
package com.nrda.pocketx86;

import android.content.Context;
import android.system.Os;
import android.util.Log;

import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.GZIPInputStream;

public final class RootfsInstaller {

    private static final String TAG = "PocketX86";

    private static final String ROOTFS_URL =
            "https://github.com/nrdavi4-hash/PocketX86/releases/download/rootfs-v1/PocketX86-rootfs-debian-arm64.tar.gz";

    private final Context context;

    private final ExecutorService executor =
            Executors.newSingleThreadExecutor();

    private final AtomicBoolean installing =
            new AtomicBoolean(false);

    private volatile HttpURLConnection connection;

    public interface Callback {
        void onProgress(String message);
        void onComplete(File rootfs);
        void onError(String error);
    }

    private static final class PendingHardLink {
        final File destination;
        final String target;

        PendingHardLink(File destination, String target) {
            this.destination = destination;
            this.target = target;
        }
    }

    public RootfsInstaller(Context context) {
        this.context = context.getApplicationContext();
    }

    public static File getRootfsDir(Context context) {
        return RuntimeInstaller.getRootfs(context);
    }

    public void install(Callback callback) {
        if (!installing.compareAndSet(false, true)) {
            callback.onError("Instalação já está em andamento.");
            return;
        }

        executor.execute(() -> {
            try {
                File rootfs = getRootfsDir(context);
                File archive = new File(
                        context.getCacheDir(),
                        "pocketx86-rootfs.tar.gz"
                );

                callback.onProgress("Baixando Debian ARM64...");

                download(archive);

                callback.onProgress("Download concluído.");
                callback.onProgress("Extraindo Debian...");

                deleteDirectory(rootfs);

                if (!rootfs.mkdirs()) {
                    throw new IOException("Falha ao criar RootFS.");
                }

                extract(archive, rootfs, callback);
                validate(rootfs);

                archive.delete();

                callback.onComplete(rootfs);

            } catch (Exception e) {
                Log.e(TAG, "Erro RootFS", e);
                callback.onError(
                        e.getMessage() == null
                                ? "Erro desconhecido."
                                : e.getMessage()
                );
            } finally {
                installing.set(false);
                connection = null;
            }
        });
    }

    private void download(File destination) throws IOException {
        connection = (HttpURLConnection)
                new URL(ROOTFS_URL).openConnection();

        connection.setConnectTimeout(20000);
        connection.setReadTimeout(30000);
        connection.setInstanceFollowRedirects(true);

        int response = connection.getResponseCode();

        if (response != 200) {
            throw new IOException("Erro HTTP: " + response);
        }

        try (
                InputStream input = new BufferedInputStream(
                        connection.getInputStream()
                );
                FileOutputStream output =
                        new FileOutputStream(destination)
        ) {
            byte[] buffer = new byte[65536];
            int length;

            while ((length = input.read(buffer)) != -1) {
                output.write(buffer, 0, length);
            }
            output.flush();
        }

        if (destination.length() == 0) {
            throw new IOException("Download vazio.");
        }
    }

    private void extract(
            File archive,
            File rootfs,
            Callback callback
    ) throws IOException {

        List<PendingHardLink> hardLinks = new ArrayList<>();

        try (
                InputStream input = new BufferedInputStream(
                        new java.io.FileInputStream(archive)
                );
                GZIPInputStream gzip = new GZIPInputStream(input);
                TarArchiveInputStream tar =
                        new TarArchiveInputStream(gzip)
        ) {
            TarArchiveEntry entry;

            byte[] buffer = new byte[65536];

            while ((entry = tar.getNextTarEntry()) != null) {
                File output = safeFile(rootfs, entry.getName());

                if (entry.isDirectory()) {
                    createDir(output);
                    continue;
                }

                createDir(output.getParentFile());

                if (entry.isSymbolicLink()) {
                    String target = entry.getLinkName();

                    validateLink(output, target, rootfs);

                    Os.symlink(target, output.getAbsolutePath());
                    continue;
                }

                if (entry.isLink()) {
                    hardLinks.add(new PendingHardLink(
                            output,
                            entry.getLinkName()
                    ));
                    continue;
                }

                if (!entry.isFile()) {
                    continue;
                }

                try (FileOutputStream out =
                             new FileOutputStream(output)) {

                    int length;

                    while ((length = tar.read(buffer)) != -1) {
                        out.write(buffer, 0, length);
                    }
                }

                int mode = entry.getMode() & 0777;

                if (mode == 0) {
                    mode = 0644;
                }

                Os.chmod(output.getAbsolutePath(), mode);
            }
        }

        callback.onProgress("Processando hardlinks...");

        for (PendingHardLink link : hardLinks) {
            File source = safeFile(rootfs, link.target);

            if (!source.isFile()) {
                throw new IOException(
                        "Hardlink não encontrado: " + link.target
                );
            }

            copyFile(source, link.destination);
        }

        callback.onProgress("Extração concluída.");
    }

    private File safeFile(File root, String path)
            throws IOException {

        String normalized = path.replace('\\', '/');

        while (normalized.startsWith("./")) {
            normalized = normalized.substring(2);
        }

        if (normalized.startsWith("/")) {
            throw new IOException("Caminho absoluto bloqueado.");
        }

        File result = new File(root, normalized);

        String rootPath = root.getCanonicalPath();
        String resultPath = result.getCanonicalPath();

        if (!resultPath.startsWith(rootPath + File.separator)) {
            throw new IOException("Caminho fora do RootFS.");
        }

        return result;
    }

    private void validateLink(
            File link,
            String target,
            File root
    ) throws IOException {

        File resolved = new File(link.getParentFile(), target);

        String rootPath = root.getCanonicalPath();
        String targetPath = resolved.getCanonicalPath();

        if (!targetPath.startsWith(rootPath + File.separator)
                && !targetPath.equals(rootPath)) {
            throw new IOException("Link simbólico fora do RootFS.");
        }
    }

    private void copyFile(File source, File destination)
            throws IOException {

        createDir(destination.getParentFile());

        try (
                InputStream input =
                        new java.io.FileInputStream(source);
                FileOutputStream output =
                        new FileOutputStream(destination)
        ) {
            byte[] buffer = new byte[65536];
            int length;

            while ((length = input.read(buffer)) != -1) {
                output.write(buffer, 0, length);
            }
        }

        Os.chmod(destination.getAbsolutePath(), 0644);
    }

    private void validate(File rootfs) throws IOException {
        if (!new File(rootfs, "usr/bin/env").exists()) {
            throw new IOException("/usr/bin/env não encontrado.");
        }

        if (!new File(rootfs, "bin/sh").exists()) {
            throw new IOException("/bin/sh não encontrado.");
        }
    }

    private void createDir(File directory) throws IOException {
        if (directory == null) return;

        if (!directory.exists() && !directory.mkdirs()) {
            throw new IOException("Falha ao criar: " + directory);
        }
    }

    private void deleteDirectory(File file) throws IOException {
        if (!file.exists()) return;

        if (isSymlink(file) || !file.isDirectory()) {
            if (!file.delete()) {
                throw new IOException("Falha ao remover: " + file);
            }
            return;
        }

        File[] children = file.listFiles();

        if (children != null) {
            for (File child : children) {
                deleteDirectory(child);
            }
        }

        if (!file.delete()) {
            throw new IOException("Falha ao remover: " + file);
        }
    }

    private boolean isSymlink(File file) {
        try {
            return !file.getCanonicalPath().equals(
                    file.getAbsolutePath()
            );
        } catch (IOException e) {
            return false;
        }
    }

    public void cancel() {
        HttpURLConnection current = connection;

        if (current != null) {
            current.disconnect();
        }

        executor.shutdownNow();
    }
}
