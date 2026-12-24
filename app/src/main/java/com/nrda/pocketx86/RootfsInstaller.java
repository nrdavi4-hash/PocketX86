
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

    private volatile boolean cancelled;
    private volatile HttpURLConnection connection;

    public interface Callback {
        void onProgress(String message);
        void onComplete(File rootfs);
        void onError(String error);
    }

    private static class HardLink {
        final File destination;
        final String target;
        final int mode;

        HardLink(File destination, String target, int mode) {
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
            File archive = new File(
                    context.getCacheDir(),
                    "pocketx86-rootfs.tar.gz"
            );

            try {
                File rootfs = getRootfsDir();
                File parent = rootfs.getParentFile();

                if (parent == null) {
                    throw new IOException("Diretório inválido.");
                }

                if (!parent.exists() && !parent.mkdirs()) {
                    throw new IOException(
                            "Não foi possível criar runtime."
                    );
                }

                progress(callback, "Baixando Debian ARM64...");
                download(archive, callback);
                checkCancelled();

                progress(callback, "Removendo RootFS antigo...");
                deleteDirectory(rootfs);
                checkCancelled();

                if (!rootfs.mkdirs() && !rootfs.isDirectory()) {
                    throw new IOException(
                            "Não foi possível criar RootFS."
                    );
                }

                progress(callback, "Extraindo Debian...");
                extract(archive, rootfs, callback);
                checkCancelled();

                progress(callback, "Validando RootFS...");
                validate(rootfs);

                archive.delete();

                progress(callback, "Instalação concluída.");

                if (callback != null) {
                    callback.onComplete(rootfs);
                }

            } catch (Exception e) {
                archive.delete();

                error(
                        callback,
                        e.getMessage() == null
                                ? e.toString()
                                : e.getMessage()
                );
            }
        });
    }

    private void download(File destination, Callback callback)
            throws IOException {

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
                    InputStream in = new BufferedInputStream(
                            conn.getInputStream()
                    );
                    OutputStream out = new BufferedOutputStream(
                            new FileOutputStream(destination)
                    )
            ) {
                byte[] buffer = new byte[32768];
                int count;

                while ((count = in.read(buffer)) != -1) {
                    checkCancelled();

                    out.write(buffer, 0, count);
                    downloaded += count;

                    if (total > 0) {
                        int percent =
                                (int) (downloaded * 100 / total);

                        progress(
                                callback,
                                "Baixando Debian: " + percent + "%"
                        );
                    }
                }

                out.flush();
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

        List<HardLink> links = new ArrayList<>();

        try (
                InputStream fileIn = new BufferedInputStream(
                        new FileInputStream(archive)
                );
                TarArchiveInputStream tar =
                        new TarArchiveInputStream(
                                new GZIPInputStream(fileIn)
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
                    mkdirs(output);
                    setMode(output, entry.getMode() & 0777);

                } else if (entry.isSymbolicLink()) {
                    mkdirs(output.getParentFile());

                    if (existsNoFollow(output)) {
                        deleteDirectory(output);
                    }

                    validateLink(
                            rootfs,
                            output,
                            entry.getLinkName()
                    );

                    Os.symlink(
                            entry.getLinkName(),
                            output.getAbsolutePath()
                    );

                } else if (entry.isLink()) {
                    links.add(new HardLink(
                            output,
                            entry.getLinkName(),
                            entry.getMode() & 0777
                    ));

                } else if (entry.isFile()) {
                    mkdirs(output.getParentFile());

                    writeFile(
                            tar,
                            output,
                            entry.getMode() & 0777
                    );
                }

                count++;

                if (count % 500 == 0) {
                    progress(
                            callback,
                            "Extraindo arquivos: " + count
                    );
                }
            }
        } catch (ErrnoException e) {
            throw new IOException(
                    "Erro criando link simbólico: " + e.getMessage(),
                    e
            );
        }

        processHardLinks(rootfs, links);
    }

    private void processHardLinks(
            File rootfs,
            List<HardLink> links
    ) throws IOException {

        List<HardLink> pending = new ArrayList<>(links);
        boolean changed;

        do {
            changed = false;

            for (int i = pending.size() - 1; i >= 0; i--) {
                checkCancelled();

                HardLink link = pending.get(i);
                File source = safeFile(rootfs, link.target);

                if (!source.isFile()) {
                    continue;
                }

                mkdirs(link.destination.getParentFile());

                copyFile(
                        source,
                        link.destination,
                        link.mode
                );

                pending.remove(i);
                changed = true;
            }

        } while (changed && !pending.isEmpty());

        if (!pending.isEmpty()) {
            throw new IOException(
                    "Hardlinks não resolvidos: " + pending.size()
            );
        }
    }

    private void writeFile(
            InputStream input,
            File output,
            int mode
    ) throws IOException {

        try (OutputStream out = new BufferedOutputStream(
                new FileOutputStream(output))) {

            byte[] buffer = new byte[32768];
            int count;

            while ((count = input.read(buffer)) != -1) {
                checkCancelled();
                out.write(buffer, 0, count);
            }
        }

        setMode(output, mode);
    }

    private void copyFile(
            File source,
            File destination,
            int mode
    ) throws IOException {

        try (
                InputStream in = new BufferedInputStream(
                        new FileInputStream(source)
                );
                OutputStream out = new BufferedOutputStream(
                        new FileOutputStream(destination)
                )
        ) {
            byte[] buffer = new byte[32768];
            int count;

            while ((count = in.read(buffer)) != -1) {
                checkCancelled();
                out.write(buffer, 0, count);
            }
        }

        setMode(destination, mode);
    }

    private File safeFile(File root, String path)
            throws IOException {

        if (path == null || path.isEmpty()) {
            throw new IOException("Caminho vazio no TAR.");
        }

        String normalized = path.replace('\\', '/');

        while (normalized.startsWith("/")) {
            normalized = normalized.substring(1);
        }

        List<String> parts = new ArrayList<>();

        for (String part : normalized.split("/")) {
            if (part.isEmpty() || ".".equals(part)) {
                continue;
            }

            if ("..".equals(part)) {
                if (parts.isEmpty()) {
                    throw new IOException(
                            "Caminho fora do RootFS: " + path
                    );
                }
                parts.remove(parts.size() - 1);
            } else {
                parts.add(part);
            }
        }

        File result = root;

        for (String part : parts) {
            result = new File(result, part);
        }

        String rootPath = root.getAbsolutePath();
        String resultPath = result.getAbsolutePath();

        if (!resultPath.equals(rootPath)
                && !resultPath.startsWith(
                        rootPath + File.separator
                )) {
            throw new IOException(
                    "Caminho inválido: " + path
            );
        }

        return result;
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
            String relative = root.toPath().relativize(
                    output.getParentFile().toPath()
            ).toString();

            for (String part : relative.split("/")) {
                if (!part.isEmpty()) {
                    parts.add(part);
                }
            }
        }

        for (String part : normalized.split("/")) {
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

    private void setMode(File file, int mode)
            throws IOException {
        try {
            Os.chmod(file.getAbsolutePath(), mode);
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

    private void mkdirs(File directory) throws IOException {
        if (directory == null || directory.isDirectory()) {
            return;
        }

        if (existsNoFollow(directory)) {
            throw new IOException(
                    "Caminho já existe e não é diretório: "
                            + directory
            );
        }

        if (!directory.mkdirs() && !directory.isDirectory()) {
            throw new IOException(
                    "Não foi possível criar: " + directory
            );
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
                    "Falha verificando: " + file
                            + " | " + e.getMessage(),
                    e
            );
        }

        try {
            if (OsConstants.S_ISDIR(stat.st_mode)
                    && !OsConstants.S_ISLNK(stat.st_mode)) {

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
            }

            // File.delete remove o link, não seu destino.
            if (!file.delete()) {
                throw new IOException(
                        "Não foi possível apagar: " + file
                );
            }

        } catch (SecurityException e) {
            throw new IOException(
                    "Permissão negada ao apagar: " + file,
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
                    "Sem permissão de execução: /usr/bin/env"
            );
        }
    }

    private void checkCancelled() throws IOException {
        if (cancelled) {
            throw new IOException("Instalação cancelada.");
        }
    }

    private void progress(
            Callback callback,
            String message
    ) {
        if (callback != null) {
            callback.onProgress(message);
        }
    }

    private void error(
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
