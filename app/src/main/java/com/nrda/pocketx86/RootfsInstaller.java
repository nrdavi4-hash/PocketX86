
package com.nrda.pocketx86;

import android.content.Context;
import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructStat;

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
        final int mode;

        PendingHardLink(
                File destination,
                String target,
                int mode
        ) {
            this.destination = destination;
            this.target = target;
            this.mode = mode;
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
                File parent = rootfs.getParentFile();

                if (parent == null) {
                    throw new IOException(
                            "Diretório RootFS inválido."
                    );
                }

                if (!parent.exists() && !parent.mkdirs()) {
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
                        "Removendo RootFS antigo..."
                );

                deleteDirectory(rootfs);

                checkCancelled();

                if (!rootfs.mkdirs() && !rootfs.isDirectory()) {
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

                notifyProgress(
                        callback,
                        "Validando instalação..."
                );

                validate(rootfs);

                archive.delete();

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
                        "Erro HTTP no download: " + response
                );
            }

            long total = conn.getContentLengthLong();
            long downloaded = 0;

            try (
                    InputStream input =
                            new BufferedInputStream(
                                    conn.getInputStream()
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

                    if (!output.exists()
                            && !output.mkdirs()) {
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

                    if (existsNoFollow(output)) {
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
                                    entry.getLinkName(),
                                    entry.getMode() & 0777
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

        processHardLinks(rootfs, hardLinks);
    }

    private void processHardLinks(
            File rootfs,
            List<PendingHardLink> links
    ) throws IOException {

        List<PendingHardLink> pending =
                new ArrayList<>(links);

        boolean progress;

        do {
            progress = false;

            for (int i = pending.size() - 1; i >= 0; i--) {
                checkCancelled();

                PendingHardLink link = pending.get(i);

                File source = safeFile(
                        rootfs,
                        link.target
                );

                if (!source.isFile()) {
                    continue;
                }

                File parent = link.destination.getParentFile();

                if (parent != null
                        && !parent.exists()
                        && !parent.mkdirs()) {
                    throw new IOException(
                            "Erro criando diretório do hardlink."
                    );
                }

                copyFile(
                        source,
                        link.destination,
                        link.mode
                );

                pending.remove(i);
                progress = true;
            }

        } while (progress && !pending.isEmpty());

        if (!pending.isEmpty()) {
            throw new IOException(
                    "Não foi possível resolver "
                            + pending.size()
                            + " hardlinks do RootFS."
            );
        }
    }

    private void writeFile(
            InputStream input,
            File output,
            int mode
    ) throws IOException {

        try (
                OutputStream out =
                        new BufferedOutputStream(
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
            File destination,
            int mode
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

        setFileMode(destination, mode);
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

        String[] parts = normalized.split("/");
        List<String> safeParts = new ArrayList<>();

        for (String part : parts) {
            if (part.isEmpty() || ".".equals(part)) {
                continue;
            }

            if ("..".equals(part)) {
                if (safeParts.isEmpty()) {
                    throw new IOException(
                            "Caminho fora do RootFS: " + path
                    );
                }

                safeParts.remove(safeParts.size() - 1);
            } else {
                safeParts.add(part);
            }
        }

        File output = root;

        for (String part : safeParts) {
            output = new File(output, part);
        }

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

        List<String> parts = new ArrayList<>();

        if (!normalized.startsWith("/")) {
            String relativeParent =
                    root.toPath().relativize(
                            output.getParentFile().toPath()
                    ).toString();

            for (String part : relativeParent.split("/")) {
                if (!part.isEmpty()) {
                    parts.add(part);
                }
            }
        }

        String[] targetParts = normalized.split("/");

        for (String part : targetParts) {
            if (part.isEmpty() || ".".equals(part)) {
                continue;
            }

            if ("..".equals(part)) {
                if (parts.isEmpty()) {
                    throw new IOException(
                            "Link fora do RootFS: " + target
                    );
                }

                parts.remove(parts.size() - 1);
            } else {
                parts.add(part);
            }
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
                    "Erro criando link simbólico: "
                            + output
                            + " | "
                            + e.getMessage(),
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
                    "Erro definindo permissões: " + file,
                    e
            );
        }
    }

    private boolean existsNoFollow(File file) {
        try {
            Os.lstat(file.getAbsolutePath());
            return true;
        } catch (ErrnoException e) {
            return false;
        }
    }

    private void deleteDirectory(File file)
            throws IOException {

        if (file == null) {
            return;
        }

        final StructStat stat;

        try {
            stat = Os.lstat(file.getAbsolutePath());
        } catch (ErrnoException e) {
            if (e.errno == OsConstants.ENOENT) {
                return;
            }

            throw new IOException(
                    "Não foi possível verificar: "
                            + file
                            + " | "
                            + e.getMessage(),
                    e
            );
        }

        try {
            if (OsConstants.S_ISDIR(stat.st_mode)) {

                File[] children = file.listFiles();

                if (children == null) {
                    throw new IOException(
                            "Não foi possível listar: " + file
                    );
                }

                for (File child : children) {
                    checkCancelled();
                    deleteDirectory(child);
                }

                Os.rmdir(file.getAbsolutePath());

            } else {
                // Arquivos e links simbólicos.
                // Não segue o destino dos links.
                Os.unlink(file.getAbsolutePath());
            }

        } catch (ErrnoException e) {
            throw new IOException(
                    "Não foi possível apagar: "
                            + file
                            + " | "
                            + e.getMessage(),
                    e
            );
        }
    }

    private void validate(File rootfs)
            throws IOException {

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
