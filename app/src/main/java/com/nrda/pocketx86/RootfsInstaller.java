
package com.nrda.pocketx86;

import android.content.Context;
import android.system.Os;
import android.util.Log;

import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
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

    private static final int BUFFER_SIZE = 64 * 1024;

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
        return new File(
                context.getFilesDir(),
                "pocketx86/runtime/rootfs"
        );
    }

    public void install(Callback callback) {

        if (!installing.compareAndSet(false, true)) {
            callback.onError("Uma instalação já está em andamento.");
            return;
        }

        executor.execute(() -> {
            try {
                File rootfs = getRootfsDir(context);

                File parent = rootfs.getParentFile();

                if (parent == null) {
                    throw new IOException("Diretório RootFS inválido.");
                }

                if (!parent.exists() && !parent.mkdirs()) {
                    throw new IOException(
                            "Não foi possível criar a pasta runtime."
                    );
                }

                File archive = new File(
                        context.getCacheDir(),
                        "pocketx86-rootfs.tar.gz"
                );

                callback.onProgress("Baixando Debian ARM64...");

                download(ROOTFS_URL, archive);

                callback.onProgress("Download concluído.");
                callback.onProgress("Preparando extração...");

                if (rootfs.exists()) {
                    deleteDirectory(rootfs);
                }

                if (!rootfs.mkdirs()) {
                    throw new IOException(
                            "Não foi possível criar o diretório RootFS."
                    );
                }

                extract(archive, rootfs, callback);

                validateRootfs(rootfs);

                archive.delete();

                callback.onProgress("RootFS Debian instalado.");

                callback.onComplete(rootfs);

            } catch (Exception e) {
                Log.e(TAG, "Erro na instalação do RootFS", e);

                callback.onError(
                        e.getMessage() == null
                                ? "Erro desconhecido na instalação."
                                : e.getMessage()
                );

            } finally {
                installing.set(false);
                connection = null;
            }
        });
    }

    private void download(
            String address,
            File destination
    ) throws IOException {

        URL url = new URL(address);

        connection = (HttpURLConnection) url.openConnection();

        connection.setConnectTimeout(20000);
        connection.setReadTimeout(30000);
        connection.setInstanceFollowRedirects(true);
        connection.setRequestProperty(
                "User-Agent",
                "PocketX86-Android"
        );

        int response = connection.getResponseCode();

        if (response != HttpURLConnection.HTTP_OK) {
            throw new IOException(
                    "Falha no download HTTP: " + response
            );
        }

        long total = connection.getContentLengthLong();
        long downloaded = 0;

        try (
                InputStream input = new BufferedInputStream(
                        connection.getInputStream()
                );

                BufferedOutputStream output =
                        new BufferedOutputStream(
                                new FileOutputStream(destination)
                        )
        ) {

            byte[] buffer = new byte[BUFFER_SIZE];

            int length;

            while ((length = input.read(buffer)) != -1) {
                output.write(buffer, 0, length);
                downloaded += length;
            }

            output.flush();
        }

        if (destination.length() == 0) {
            throw new IOException("Arquivo RootFS vazio.");
        }

        Log.i(
                TAG,
                "Download concluído: " + downloaded +
                        " bytes de " + total
        );
    }

    private void extract(
            File archive,
            File destination,
            Callback callback
    ) throws IOException {

        List<PendingHardLink> hardLinks =
                new ArrayList<>();

        long extracted = 0;

        try (
                InputStream fileInput =
                        new BufferedInputStream(
                                new java.io.FileInputStream(archive)
                        );

                GZIPInputStream gzip =
                        new GZIPInputStream(fileInput);

                TarArchiveInputStream tar =
                        new TarArchiveInputStream(gzip)
        ) {

            TarArchiveEntry entry;

            byte[] buffer = new byte[BUFFER_SIZE];

            while ((entry = tar.getNextTarEntry()) != null) {

                String name = entry.getName();

                File output = resolvePath(destination, name);

                if (entry.isDirectory()) {

                    createDirectory(output);
                    continue;
                }

                File parent = output.getParentFile();

                if (parent != null) {
                    createDirectory(parent);
                }

                if (entry.isSymbolicLink()) {

                    String target = entry.getLinkName();

                    validateLinkTarget(output, target);

                    if (output.exists() || isSymlink(output)) {
                        deletePath(output);
                    }

                    Os.symlink(target, output.getAbsolutePath());
                    continue;
                }

                if (entry.isLink()) {

                    String target = entry.getLinkName();

                    File source = resolvePath(destination, target);

                    hardLinks.add(
                            new PendingHardLink(output, target)
                    );

                    continue;
                }

                if (!entry.isFile()) {
                    continue;
                }

                try (
                        FileOutputStream outputStream =
                                new FileOutputStream(output)
                ) {

                    int length;

                    while ((length = tar.read(buffer)) != -1) {
                        outputStream.write(buffer, 0, length);
                        extracted += length;
                    }

                    outputStream.getFD().sync();
                }

                int mode = entry.getMode() & 0777;

                if (mode == 0) {
                    mode = 0644;
                }

                Os.chmod(output.getAbsolutePath(), mode);

                if (extracted > 0 &&
                        extracted % (32L * 1024 * 1024) < BUFFER_SIZE) {

                    callback.onProgress(
                            "Extraídos: " +
                                    (extracted / (1024 * 1024)) +
                                    " MB"
                    );
                }
            }
        }

        callback.onProgress("Criando hardlinks...");

        for (PendingHardLink link : hardLinks) {

            File source = resolvePath(
                    destination,
                    link.target
            );

            if (!source.isFile()) {
                throw new IOException(
                        "Destino do hardlink não encontrado: " +
                                link.target
                );
            }

            File parent = link.destination.getParentFile();

            if (parent != null) {
                createDirectory(parent);
            }

            copyFile(source, link.destination);
        }

        callback.onProgress("Extração concluída.");
    }

    private File resolvePath(
            File root,
            String path
    ) throws IOException {

        if (path == null || path.isEmpty()) {
            throw new IOException("Caminho vazio no arquivo TAR.");
        }

        String normalized = path.replace('\\', '/');

        while (normalized.startsWith("./")) {
            normalized = normalized.substring(2);
        }

        if (normalized.startsWith("/")) {
            throw new IOException(
                    "Caminho absoluto bloqueado: " + path
            );
        }

        File result = new File(root, normalized);

        String rootPath = root.getCanonicalPath();
        String resultPath = result.getCanonicalPath();

        if (!resultPath.startsWith(rootPath + File.separator)) {
            throw new IOException(
                    "Caminho fora do RootFS: " + path
            );
        }

        return result;
    }

    private void validateLinkTarget(
            File link,
            String target
    ) throws IOException {

        if (target == null || target.isEmpty()) {
            throw new IOException("Link simbólico inválido.");
        }

        File parent = link.getParentFile();

        File resolved = new File(parent, target);

        String root = getRootfsDir(context).getCanonicalPath();

        String resolvedPath = resolved.getCanonicalPath();

        if (!resolvedPath.equals(root) &&
                !resolvedPath.startsWith(root + File.separator)) {

            throw new IOException(
                    "Link simbólico fora do RootFS: " + target
            );
        }
    }

    private void validateRootfs(File rootfs)
            throws IOException {

        File env = new File(rootfs, "usr/bin/env");
        File shell = new File(rootfs, "bin/sh");

        if (!env.exists()) {
            throw new IOException(
                    "RootFS inválido: /usr/bin/env ausente."
            );
        }

        if (!shell.exists()) {
            throw new IOException(
                    "RootFS inválido: /bin/sh ausente."
            );
        }

        if (!env.canExecute()) {
            Log.w(TAG, "/usr/bin/env sem permissão de execução.");
        }

        Log.i(TAG, "RootFS validado: " + rootfs.getAbsolutePath());
    }

    private void createDirectory(File directory)
            throws IOException {

        if (directory == null) {
            throw new IOException("Diretório inválido.");
        }

        if (!directory.exists() && !directory.mkdirs()) {
            throw new IOException(
                    "Falha ao criar: " +
                            directory.getAbsolutePath()
            );
        }
    }

    private void copyFile(
            File source,
            File destination
    ) throws IOException {

        try (
                InputStream input =
                        new java.io.FileInputStream(source);

                FileOutputStream output =
                        new FileOutputStream(destination)
        ) {

            byte[] buffer = new byte[BUFFER_SIZE];

            int length;

            while ((length = input.read(buffer)) != -1) {
                output.write(buffer, 0, length);
            }

            output.flush();
        }

        Os.chmod(
                destination.getAbsolutePath(),
                0644
        );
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

    private void deletePath(File file) throws IOException {
        if (isSymlink(file)) {
            Os.unlink(file.getAbsolutePath());
        } else {
            deleteDirectory(file);
        }
    }

    private void deleteDirectory(File file) throws IOException {
        if (!file.exists()) {
            return;
        }

        if (isSymlink(file) || !file.isDirectory()) {
            if (!file.delete()) {
                throw new IOException(
                        "Não foi possível remover: " + file
                );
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
            throw new IOException(
                    "Não foi possível remover: " + file
            );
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
