
package com.nrda.pocketx86;

import android.content.Context;
import android.system.ErrnoException;
import android.system.Os;

import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.GZIPInputStream;

public final class RootfsInstaller {

    private static final String ROOTFS_URL =
            "https://github.com/nrdavi4-hash/PocketX86/releases/download/rootfs-v1/PocketX86-rootfs-debian-arm64.tar.gz";

    private static final ExecutorService EXECUTOR =
            Executors.newSingleThreadExecutor();

    private final Context context;

    private volatile boolean cancelled = false;
    private volatile HttpURLConnection connection;

    public interface Callback {
        void onProgress(String message);
        void onComplete(File rootfs);
        void onError(String error);
    }

    private static class PendingHardLink {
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

    public File getRootfsDir() {
        return new File(
                context.getFilesDir(),
                "pocketx86/runtime/rootfs"
        );
    }

    public static File getRootfsDir(Context context) {
        return new File(
                context.getFilesDir(),
                "pocketx86/runtime/rootfs"
        );
    }

    public void install(Callback callback) {
        cancelled = false;

        EXECUTOR.execute(() -> {
            try {
                File rootfs = getRootfsDir();
                File home = rootfs.getParentFile();

                if (home == null) {
                    throw new IOException("Diretório inválido.");
                }

                if (!home.exists() && !home.mkdirs()) {
                    throw new IOException(
                            "Não foi possível criar runtime."
                    );
                }

                File archive = new File(
                        context.getCacheDir(),
                        "pocketx86-rootfs.tar.gz"
                );

                notifyProgress(
                        callback,
                        "Baixando Debian ARM64..."
                );

                download(archive, callback);
                checkCancelled();

                notifyProgress(
                        callback,
                        "Preparando RootFS..."
                );

                deleteDirectory(rootfs);

                if (!rootfs.mkdirs()) {
                    throw new IOException(
                            "Não foi possível criar RootFS."
                    );
                }

                notifyProgress(
                        callback,
                        "Extraindo Debian..."
                );

                extract(archive, rootfs, callback);

                checkCancelled();
                validate(rootfs);

                if (!archive.delete()) {
                    archive.deleteOnExit();
                }

                notifyProgress(
                        callback,
                        "Debian ARM64 instalado."
                );

                if (callback != null) {
                    callback.onComplete(rootfs);
                }

            } catch (Exception e) {
                notifyError(
                        callback,
                        e.getMessage() == null
                                ? "Erro desconhecido na instalação."
                                : e.getMessage()
                );
            }
        });
    }

    private void download(
            File destination,
            Callback callback
    ) throws IOException {

        HttpURLConnection conn =
                (HttpURLConnection) new URL(ROOTFS_URL)
                        .openConnection();

        connection = conn;

        conn.setConnectTimeout(30000);
        conn.setReadTimeout(60000);
        conn.setInstanceFollowRedirects(true);
        conn.setRequestProperty(
                "User-Agent",
                "PocketX86-Android"
        );

        try {
            int response = conn.getResponseCode();

            if (response != HttpURLConnection.HTTP_OK) {
                throw new IOException(
                        "Erro no download HTTP: " + response
                );
            }

            long total = conn.getContentLengthLong();
            long downloaded = 0;

            try (
                    InputStream input = new BufferedInputStream(
                            conn.getInputStream()
                    );
                    OutputStream output = new BufferedOutputStream(
                            new FileOutputStream(destination)
                    )
            ) {
                byte[] buffer = new byte[32768];
                int count;

                while ((count = input.read(buffer)) != -1) {
                    checkCancelled();

                    output.write(buffer, 0, count);
                    downloaded += count;

                    if (total > 0) {
                        int percent = (int) (
                                downloaded * 100 / total
                        );

                        notifyProgress(
                                callback,
                                "Baixando Debian: " + percent + "%"
                        );
                    }
                }

                output.flush();
            }

        } finally {
            conn.disconnect();

            if (connection == conn) {
                connection = null;
            }
        }
    }

    private void extract(
            File archive,
            File rootfs,
            Callback callback
    ) throws IOException {

        List<PendingHardLink> hardLinks =
                new ArrayList<>();

        try (
                InputStream fileInput =
                        new BufferedInputStream(
                                new FileInputStream(archive)
                        );

                TarArchiveInputStream tar =
                        new TarArchiveInputStream(
                                new GZIPInputStream(fileInput)
                        )
        ) {
            TarArchiveEntry entry;
            int count = 0;

            while ((entry = tar.getNextTarEntry()) != null) {
                checkCancelled();

                File output = safeFile(
                        rootfs,
                        entry.getName()
                );

                if (entry.isDirectory()) {

                    if (!output.exists() && !output.mkdirs()) {
                        throw new IOException(
                                "Erro criando diretório: " + output
                        );
                    }

                    setFileMode(
                            output,
                            entry.getMode() & 0777
                    );

                } else if (entry.isSymbolicLink()) {

                    File parent = output.getParentFile();

                    if (parent != null
                            && !parent.exists()
                            && !parent.mkdirs()) {
                        throw new IOException(
                                "Erro criando diretório do link."
                        );
                    }

                    if (output.exists() || isSymlink(output)) {
                        deleteDirectory(output);
                    }

                    validateLink(
                            rootfs,
                            output,
                            entry.getLinkName()
                    );

                    createSymlink(
                            entry.getLinkName(),
                            output
                    );

                } else if (entry.isLink()) {

                    hardLinks.add(
                            new PendingHardLink(
                                    output,
                                    entry.getLinkName()
                            )
                    );

                } else if (entry.isFile()) {

                    File parent = output.getParentFile();

                    if (parent != null
                            && !parent.exists()
                            && !parent.mkdirs()) {
                        throw new IOException(
                                "Erro criando diretório: " + parent
                        );
                    }

                    writeFile(
                            tar,
                            output,
                            entry.getMode() & 0777
                    );
                }

                count++;

                if (count % 500 == 0) {
                    notifyProgress(
                            callback,
                            "Extraindo arquivos: " + count
                    );
                }
            }
        }

        notifyProgress(
                callback,
                "Processando hardlinks..."
        );

        for (PendingHardLink link : hardLinks) {
            checkCancelled();

            File source = safeFile(
                    rootfs,
                    link.target
            );

            if (!source.isFile()) {
                throw new IOException(
                        "Hardlink de origem não encontrado: "
                                + link.target
                );
            }

            File parent = link.destination.getParentFile();

            if (parent != null && !parent.exists()
                    && !parent.mkdirs()) {
                throw new IOException(
                        "Erro criando diretório do hardlink."
                );
            }

            copyFile(source, link.destination);
        }
    }

    private void writeFile(
            InputStream input,
            File output,
            int mode
    ) throws IOException {

        try (
                OutputStream out = new BufferedOutputStream(
                        new FileOutputStream(output)
                )
        ) {
            byte[] buffer = new byte[32768];
            int count;

            while ((count = input.read(buffer)) != -1) {
                checkCancelled();
                out.write(buffer, 0, count);
            }

            out.flush();
        }

        setFileMode(output, mode);
    }

    private void copyFile(
            File source,
            File destination
    ) throws IOException {

        try (
                InputStream input =
                        new BufferedInputStream(
                                new FileInputStream(source)
                        );
                OutputStream output =
                        new BufferedOutputStream(
                                new FileOutputStream(destination)
                        )
        ) {
            byte[] buffer = new byte[32768];
            int count;

            while ((count = input.read(buffer)) != -1) {
                checkCancelled();
                output.write(buffer, 0, count);
            }

            output.flush();
        }

        setFileMode(destination, 0644);
    }

    private File safeFile(
            File root,
            String path
    ) throws IOException {

        if (path == null || path.isEmpty()) {
            throw new IOException("Caminho vazio no TAR.");
        }

        String normalized = path.replace('\\', '/');

        while (normalized.startsWith("/")) {
            normalized = normalized.substring(1);
        }

        File output = new File(root, normalized);

        String rootPath = root.getCanonicalPath();
        String outputPath = output.getAbsolutePath();

        if (!outputPath.equals(rootPath)
                && !outputPath.startsWith(
                        rootPath + File.separator
                )) {
            throw new IOException(
                    "Caminho fora do RootFS: " + path
            );
        }

        return output;
    }

    private void validateLink(
            File root,
            File output,
            String target
    ) throws IOException {

        if (target == null || target.isEmpty()) {
            throw new IOException("Link sem destino.");
        }

        String normalized = target.replace('\\', '/');

        File resolved;

        if (normalized.startsWith("/")) {
            resolved = new File(
                    root,
                    normalized.substring(1)
            );
        } else {
            resolved = new File(
                    output.getParentFile(),
                    normalized
            );
        }

        String rootPath = root.getCanonicalPath();
        String targetPath = resolved.getCanonicalPath();

        if (!targetPath.equals(rootPath)
                && !targetPath.startsWith(
                        rootPath + File.separator
                )) {
            throw new IOException(
                    "Link fora do RootFS: " + target
            );
        }
    }

    private void createSymlink(
            String target,
            File output
    ) throws IOException {

        try {
            Os.symlink(
                    target,
                    output.getAbsolutePath()
            );
        } catch (ErrnoException e) {
            throw new IOException(
                    "Erro ao criar link: " + output,
                    e
            );
        }
    }

    private void setFileMode(
            File file,
            int mode
    ) throws IOException {

        try {
            Os.chmod(
                    file.getAbsolutePath(),
                    mode
            );
        } catch (ErrnoException e) {
            throw new IOException(
                    "Erro ao definir permissões: " + file,
                    e
            );
        }
    }

    private void validate(File rootfs) throws IOException {

        File env = new File(rootfs, "usr/bin/env");
        File shell = new File(rootfs, "bin/sh");

        if (!env.exists()) {
            throw new IOException(
                    "RootFS inválido: /usr/bin/env ausente."
            );
        }

        if (!shell.exists()) {
            shell = new File(rootfs, "usr/bin/sh");
        }

        if (!shell.exists()) {
            throw new IOException(
                    "RootFS inválido: /bin/sh ausente."
            );
        }

        if (!env.canExecute()) {
            throw new IOException(
                    "Permissão de execução ausente: /usr/bin/env"
            );
        }
    }

    private void deleteDirectory(
            File file
    ) throws IOException {

        if (file == null || !file.exists() && !isSymlink(file)) {
            return;
        }

        if (file.isDirectory() && !isSymlink(file)) {
            File[] children = file.listFiles();

            if (children != null) {
                for (File child : children) {
                    deleteDirectory(child);
                }
            }
        }

        if (!file.delete()) {
            throw new IOException(
                    "Não foi possível apagar: " + file
            );
        }
    }

    private boolean isSymlink(File file) throws IOException {

        if (file == null) {
            return false;
        }

        File absolute = file.getAbsoluteFile();
        File canonical = file.getCanonicalFile();

        return !canonical.equals(absolute);
    }

    private void checkCancelled() throws IOException {
        if (cancelled) {
            throw new IOException(
                    "Instalação cancelada."
            );
        }
    }

    private void notifyProgress(
            Callback callback,
            String message
    ) {
        if (callback != null) {
            callback.onProgress(message);
        }
    }

    private void notifyError(
            Callback callback,
            String message
    ) {
        if (callback != null) {
            callback.onError(message);
        }
    }

    public void cancel() {
        cancelled = true;

        HttpURLConnection conn = connection;

        if (conn != null) {
            conn.disconnect();
        }
    }
}
