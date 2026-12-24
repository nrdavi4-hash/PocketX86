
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

public final class RootfsInstaller {

    private static final String ROOTFS_URL =
            "https://github.com/nrdavi4-hash/PocketX86/releases/download/rootfs-v1/PocketX86-rootfs-debian-arm64.tar.gz";

    private static volatile boolean cancelled = false;
    private static volatile HttpURLConnection connection;

    private static final ExecutorService EXECUTOR =
            Executors.newSingleThreadExecutor();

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

    public static File getRootfsDir(Context context) {
        return new File(
                context.getFilesDir(),
                "pocketx86/runtime/rootfs"
        );
    }

    public static void install(Callback callback) {
        cancelled = false;

        EXECUTOR.execute(() -> {
            try {
                Context context = PocketX86Application.getContext();

                if (context == null) {
                    throw new IOException(
                            "Contexto da aplicação indisponível."
                    );
                }

                File rootfs = getRootfsDir(context);
                File home = rootfs.getParentFile();

                if (home == null) {
                    throw new IOException(
                            "Diretório do runtime inválido."
                    );
                }

                if (!home.exists() && !home.mkdirs()) {
                    throw new IOException(
                            "Não foi possível criar o runtime."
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
                        "Preparando instalação do Debian..."
                );

                deleteDirectory(rootfs);

                if (!rootfs.mkdirs()) {
                    throw new IOException(
                            "Não foi possível criar a pasta RootFS."
                    );
                }

                extract(archive, rootfs, callback);

                checkCancelled();

                if (!archive.delete()) {
                    archive.deleteOnExit();
                }

                validate(rootfs);

                notifyProgress(
                        callback,
                        "Debian ARM64 instalado com sucesso."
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

    private static void download(
            File destination,
            Callback callback
    ) throws IOException {

        URL url = new URL(ROOTFS_URL);

        connection = (HttpURLConnection) url.openConnection();
        connection.setConnectTimeout(30000);
        connection.setReadTimeout(60000);
        connection.setInstanceFollowRedirects(true);
        connection.setRequestProperty(
                "User-Agent",
                "PocketX86-Android"
        );

        int response = connection.getResponseCode();

        if (response != HttpURLConnection.HTTP_OK) {
            throw new IOException(
                    "Falha no download. HTTP " + response
            );
        }

        long total = connection.getContentLengthLong();
        long downloaded = 0;

        try (
                InputStream input = new BufferedInputStream(
                        connection.getInputStream()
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
        } finally {
            if (connection != null) {
                connection.disconnect();
                connection = null;
            }
        }
    }

    private static void extract(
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
                                new java.util.zip.GZIPInputStream(
                                        fileInput
                                )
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
                                "Falha criando diretório: "
                                        + output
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
                                "Falha criando diretório do link."
                        );
                    }

                    String target = entry.getLinkName();

                    validateLink(
                            output,
                            target
                    );

                    createSymlink(target, output);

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
                                "Falha criando diretório: "
                                        + parent
                        );
                    }

                    writeFile(
                            tar,
                            output,
                            entry.getMode() & 0777
                    );

                } else {
                    // Ignora entradas especiais, como dispositivos.
                    continue;
                }

                count++;

                if (count % 500 == 0) {
                    notifyProgress(
                            callback,
                            "Extraindo Debian: "
                                    + count + " arquivos..."
                    );
                }
            }
        }

        checkCancelled();

        notifyProgress(
                callback,
                "Processando links internos..."
        );

        for (PendingHardLink link : hardLinks) {
            checkCancelled();

            File source = safeFile(
                    rootfs,
                    link.target
            );

            if (!source.isFile()) {
                throw new IOException(
                        "Destino de hardlink não encontrado: "
                                + link.target
                );
            }

            File parent = link.destination.getParentFile();

            if (parent != null && !parent.exists()
                    && !parent.mkdirs()) {
                throw new IOException(
                        "Não foi possível criar pasta do hardlink."
                );
            }

            copyFile(
                    source,
                    link.destination
            );
        }
    }

    private static void writeFile(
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

    private static void copyFile(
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

    private static File safeFile(
            File root,
            String path
    ) throws IOException {

        if (path == null || path.isEmpty()) {
            throw new IOException("Caminho vazio no TAR.");
        }

        File output = new File(root, path);

        String rootPath = root.getCanonicalPath();
        String outputPath = output.getCanonicalPath();

        if (!outputPath.equals(rootPath)
                && !outputPath.startsWith(
                        rootPath + File.separator
                )) {
            throw new IOException(
                    "Caminho inválido no RootFS: " + path
            );
        }

        return output;
    }

    private static void validateLink(
            File output,
            String target
    ) throws IOException {

        if (target == null || target.isEmpty()) {
            throw new IOException(
                    "Link simbólico sem destino."
            );
        }

        File targetFile = new File(target);

        File resolved = targetFile.isAbsolute()
                ? targetFile
                : new File(
                        output.getParentFile(),
                        target
                );

        String parentPath =
                output.getParentFile().getCanonicalPath();

        String targetPath =
                resolved.getCanonicalPath();

        // Links absolutos do Linux são permitidos apenas
        // se apontarem para dentro do RootFS.
        File root = output;

        while (root.getParentFile() != null
                && !root.getName().equals("rootfs")) {
            root = root.getParentFile();
        }

        String rootPath = root.getCanonicalPath();

        if (!targetPath.equals(rootPath)
                && !targetPath.startsWith(
                        rootPath + File.separator
                )) {
            throw new IOException(
                    "Link simbólico fora do RootFS: "
                            + target
            );
        }
    }

    private static void createSymlink(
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
                    "Erro ao criar link simbólico: "
                            + output,
                    e
            );
        }
    }

    private static void setFileMode(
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
                    "Erro ao definir permissões: "
                            + file,
                    e
            );
        }
    }

    private static void validate(
            File rootfs
    ) throws IOException {

        File env = new File(
                rootfs,
                "usr/bin/env"
        );

        File shell = new File(
                rootfs,
                "bin/sh"
        );

        if (!env.exists()) {
            throw new IOException(
                    "RootFS inválido: /usr/bin/env ausente."
            );
        }

        if (!shell.exists()) {
            shell = new File(
                    rootfs,
                    "usr/bin/sh"
            );
        }

        if (!shell.exists()) {
            throw new IOException(
                    "RootFS inválido: /bin/sh ausente."
            );
        }
    }

    private static void deleteDirectory(
            File file
    ) throws IOException {

        if (file == null || !file.exists()) {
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

    private static boolean isSymlink(
            File file
    ) throws IOException {

        File canonical = file.getCanonicalFile();
        File absolute = file.getAbsoluteFile();

        return !canonical.equals(absolute);
    }

    private static void checkCancelled()
            throws IOException {

        if (cancelled) {
            throw new IOException(
                    "Instalação cancelada."
            );
        }
    }

    private static void notifyProgress(
            Callback callback,
            String message
    ) {
        if (callback != null) {
            callback.onProgress(message);
        }
    }

    private static void notifyError(
            Callback callback,
            String message
    ) {
        if (callback != null) {
            callback.onError(message);
        }
    }

    public static void cancel() {
        cancelled = true;

        if (connection != null) {
            connection.disconnect();
            connection = null;
        }
    }
}
