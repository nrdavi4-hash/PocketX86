
package com.nrda.pocketx86;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.StatFs;
import android.system.Os;
import android.util.Log;

import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class RootfsInstaller {

    private static final String TAG = "PocketX86";

    private static final String DOWNLOAD_URL =
            "https://github.com/nrdavi4-hash/PocketX86/releases/download/rootfs-v1/PocketX86-rootfs-debian-arm64.tar.gz";

    private static final long MIN_FREE_SPACE =
            256L * 1024L * 1024L;

    private static final int CONNECT_TIMEOUT = 30000;
    private static final int READ_TIMEOUT = 60000;

    public interface Callback {

        void onProgress(String message, int percent);

        void onSuccess(File rootfs);

        void onError(String error);
    }

    private final Context context;

    private final Handler mainHandler =
            new Handler(Looper.getMainLooper());

    private final ExecutorService executor =
            Executors.newSingleThreadExecutor();

    private volatile boolean cancelled = false;

    public RootfsInstaller(Context context) {

        if (context == null) {
            throw new IllegalArgumentException(
                    "Context não pode ser nulo."
            );
        }

        this.context = context.getApplicationContext();
    }

    public void install(Callback callback) {

        if (callback == null) {
            return;
        }

        cancelled = false;

        executor.execute(() -> {

            try {

                installInternal(callback);

            } catch (Exception e) {

                Log.e(TAG, "Erro instalando RootFS", e);

                postError(callback, errorMessage(e));
            }
        });
    }

    private void installInternal(Callback callback)
            throws Exception {

        File home = new File(
                context.getFilesDir(),
                "pocketx86"
        );

        File runtime = new File(home, "runtime");

        File target = new File(runtime, "rootfs");

        File staging = new File(runtime, "rootfs-installing");

        File backup = new File(runtime, "rootfs-backup");

        File archive = new File(
                context.getCacheDir(),
                "pocketx86-rootfs.tar.gz"
        );

        if (!runtime.exists() && !runtime.mkdirs()) {
            throw new IOException(
                    "Não foi possível criar a pasta runtime."
            );
        }

        checkCancelled();
        checkFreeSpace(runtime);

        postProgress(
                callback,
                "Preparando instalação do Debian...",
                2
        );

        if (staging.exists()) {
            deleteRecursively(staging);
        }

        if (backup.exists()) {
            deleteRecursively(backup);
        }

        if (archive.exists() && !archive.delete()) {
            throw new IOException(
                    "Não foi possível remover o download antigo."
            );
        }

        downloadArchive(archive, callback);

        checkCancelled();

        if (!staging.mkdirs()) {
            throw new IOException(
                    "Não foi possível criar a pasta temporária."
            );
        }

        postProgress(
                callback,
                "Extraindo Debian ARM64...",
                72
        );

        extractTarGz(archive, staging, callback);

        checkCancelled();

        postProgress(
                callback,
                "Verificando arquivos do Debian...",
                94
        );

        File env = new File(staging, "usr/bin/env");

        if (!env.isFile() || !env.canRead()) {
            throw new IOException(
                    "RootFS inválido: usr/bin/env não encontrado."
            );
        }

        File bin = new File(staging, "usr/bin");

        if (!bin.isDirectory()) {
            throw new IOException(
                    "Diretório usr/bin não encontrado."
            );
        }

        postProgress(
                callback,
                "Finalizando instalação...",
                97
        );

        if (target.exists()) {

            if (!target.renameTo(backup)) {
                throw new IOException(
                        "Não foi possível guardar o RootFS anterior."
                );
            }
        }

        if (!staging.renameTo(target)) {

            if (backup.exists()) {
                backup.renameTo(target);
            }

            throw new IOException(
                    "Não foi possível ativar o novo RootFS."
            );
        }

        if (backup.exists()) {
            deleteRecursively(backup);
        }

        if (archive.exists()) {
            archive.delete();
        }

        postProgress(
                callback,
                "Debian ARM64 instalado!",
                100
        );

        postSuccess(callback, target);
    }

    private void downloadArchive(
            File destination,
            Callback callback
    ) throws Exception {

        HttpURLConnection connection = null;

        try {

            URL url = new URL(DOWNLOAD_URL);

            connection =
                    (HttpURLConnection) url.openConnection();

            connection.setRequestMethod("GET");
            connection.setConnectTimeout(CONNECT_TIMEOUT);
            connection.setReadTimeout(READ_TIMEOUT);
            connection.setInstanceFollowRedirects(true);

            connection.setRequestProperty(
                    "User-Agent",
                    "PocketX86-Android"
            );

            connection.setRequestProperty(
                    "Accept",
                    "application/octet-stream"
            );

            int response = connection.getResponseCode();

            if (response != HttpURLConnection.HTTP_OK) {
                throw new IOException(
                        "Download falhou. HTTP " + response
                );
            }

            long total = connection.getContentLengthLong();

            try (
                    InputStream input =
                            new BufferedInputStream(
                                    connection.getInputStream()
                            );

                    FileOutputStream fileOutput =
                            new FileOutputStream(destination);

                    BufferedOutputStream output =
                            new BufferedOutputStream(fileOutput)
            ) {

                byte[] buffer = new byte[32768];

                long downloaded = 0;

                int count;

                while ((count = input.read(buffer)) != -1) {

                    checkCancelled();

                    output.write(buffer, 0, count);

                    downloaded += count;

                    int progress = 5;

                    if (total > 0) {
                        progress = 5 + (int) (
                                downloaded * 65 / total
                        );
                    }

                    postProgress(
                            callback,
                            "Baixando Debian: "
                                    + formatSize(downloaded)
                                    + (total > 0
                                    ? " / " + formatSize(total)
                                    : ""),
                            Math.min(progress, 70)
                    );
                }

                output.flush();
            }

            if (!destination.isFile()
                    || destination.length() == 0) {

                throw new IOException(
                        "Download vazio ou inválido."
                );
            }

        } finally {

            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private void extractTarGz(
            File archive,
            File destination,
            Callback callback
    ) throws Exception {

        List<File> directories = new ArrayList<>();

        List<HardLinkEntry> pendingHardLinks =
                new ArrayList<>();

        try (
                FileInputStream fileInput =
                        new FileInputStream(archive);

                BufferedInputStream buffered =
                        new BufferedInputStream(fileInput);

                GzipCompressorInputStream gzip =
                        new GzipCompressorInputStream(buffered);

                TarArchiveInputStream tar =
                        new TarArchiveInputStream(gzip)
        ) {

            TarArchiveEntry entry;

            int count = 0;

            while ((entry = tar.getNextTarEntry()) != null) {

                checkCancelled();

                count++;

                String name = cleanEntryName(entry.getName());

                if (name.isEmpty() || ".".equals(name)) {
                    continue;
                }

                File output = resolveSafePath(
                        destination,
                        name
                );

                ensureSafeParent(destination, output);

                if (entry.isDirectory()) {

                    if (output.exists()
                            && !Files.isSymbolicLink(output.toPath())
                            && !output.isDirectory()) {

                        throw new IOException(
                                "Conflito de diretório: " + name
                        );
                    }

                    if (!output.exists() && !output.mkdirs()) {
                        throw new IOException(
                                "Falha criando diretório: " + name
                        );
                    }

                    directories.add(output);

                } else if (entry.isSymbolicLink()) {

                    if (output.exists()
                            || Files.isSymbolicLink(output.toPath())) {
                        deleteRecursively(output);
                    }

                    Os.symlink(
                            entry.getLinkName(),
                            output.getAbsolutePath()
                    );

                } else if (entry.isLink()) {

                    String linkName = cleanEntryName(
                            entry.getLinkName()
                    );

                    pendingHardLinks.add(
                            new HardLinkEntry(
                                    name,
                                    linkName,
                                    entry.getMode() & 0777
                            )
                    );

                } else if (entry.isFile()) {

                    if (output.exists()
                            || Files.isSymbolicLink(output.toPath())) {
                        deleteRecursively(output);
                    }

                    try (
                            FileOutputStream fileOutput =
                                    new FileOutputStream(output);

                            BufferedOutputStream bufferedOutput =
                                    new BufferedOutputStream(fileOutput)
                    ) {

                        byte[] buffer = new byte[32768];

                        int length;

                        while ((length = tar.read(buffer)) != -1) {

                            checkCancelled();

                            bufferedOutput.write(
                                    buffer,
                                    0,
                                    length
                            );
                        }

                        bufferedOutput.flush();
                    }

                    int mode = entry.getMode() & 0777;

                    Os.chmod(
                            output.getAbsolutePath(),
                            mode
                    );

                } else {

                    Log.w(
                            TAG,
                            "Entrada especial ignorada: " + name
                    );
                }

                if (count % 100 == 0) {

                    postProgress(
                            callback,
                            "Extraindo: " + name,
                            80
                    );
                }
            }
        }

        // Resolver hardlinks pendentes com cópias normais.
        while (!pendingHardLinks.isEmpty()) {

            checkCancelled();

            boolean progress = false;

            for (int i = pendingHardLinks.size() - 1;
                    i >= 0; i--) {

                HardLinkEntry hardLink =
                        pendingHardLinks.get(i);

                File source = resolveSafePath(
                        destination,
                        hardLink.target
                );

                File output = resolveSafePath(
                        destination,
                        hardLink.name
                );

                if (!source.isFile()
                        || Files.isSymbolicLink(source.toPath())) {
                    continue;
                }

                ensureSafeParent(destination, output);

                if (output.exists()
                        || Files.isSymbolicLink(output.toPath())) {

                    throw new IOException(
                            "Destino de hardlink já existe: "
                                    + hardLink.name
                    );
                }

                try (
                        FileInputStream input =
                                new FileInputStream(source);

                        FileOutputStream fileOutput =
                                new FileOutputStream(output);

                        BufferedOutputStream bufferedOutput =
                                new BufferedOutputStream(fileOutput)
                ) {

                    byte[] buffer = new byte[32768];

                    int length;

                    while ((length = input.read(buffer)) != -1) {

                        checkCancelled();

                        bufferedOutput.write(
                                buffer,
                                0,
                                length
                        );
                    }

                    bufferedOutput.flush();
                }

                Os.chmod(
                        output.getAbsolutePath(),
                        hardLink.mode
                );

                pendingHardLinks.remove(i);

                progress = true;
            }

            if (!progress) {
                throw new IOException(
                        "Não foi possível resolver os hardlinks "
                                + "pendentes do Debian."
                );
            }
        }

        // Aplicar permissões das pastas.
        for (int i = directories.size() - 1; i >= 0; i--) {

            File directory = directories.get(i);

            if (directory.isDirectory()
                    && !Files.isSymbolicLink(directory.toPath())) {

                Os.chmod(
                        directory.getAbsolutePath(),
                        0755
                );
            }
        }
    }

    private String cleanEntryName(String name)
            throws IOException {

        if (name == null) {
            throw new IOException("Nome TAR inválido.");
        }

        String clean = name.replace('\\', '/');

        while (clean.startsWith("./")) {
            clean = clean.substring(2);
        }

        if (clean.startsWith("/")
                || clean.contains("\0")) {

            throw new IOException(
                    "Caminho TAR não permitido: " + name
            );
        }

        String[] parts = clean.split("/");

        for (String part : parts) {

            if ("..".equals(part)) {
                throw new IOException(
                        "Tentativa de sair do RootFS: " + name
                );
            }
        }

        return clean;
    }

    private File resolveSafePath(
            File root,
            String relative
    ) throws IOException {

        File output = new File(root, relative);

        String rootPath = root.getCanonicalPath()
                + File.separator;

        String outputPath = output.getCanonicalPath();

        if (!outputPath.startsWith(rootPath)) {
            throw new IOException(
                    "Caminho fora do RootFS: " + relative
            );
        }

        return output;
    }

    private void ensureSafeParent(
            File root,
            File output
    ) throws IOException {

        File parent = output.getParentFile();

        if (parent == null) {
            throw new IOException(
                    "Diretório de destino inválido."
            );
        }

        String rootPath = root.getCanonicalPath();

        String parentPath = parent.getCanonicalPath();

        if (!parentPath.equals(rootPath)
                && !parentPath.startsWith(
                        rootPath + File.separator
                )) {

            throw new IOException(
                    "Diretório fora do RootFS."
            );
        }

        File current = root;

        String relative = root.toPath()
                .relativize(parent.toPath())
                .toString();

        if (relative.isEmpty()) {
            return;
        }

        for (String part : relative.split(File.separator)) {

            current = new File(current, part);

            if (Files.isSymbolicLink(current.toPath())) {
                throw new IOException(
                        "Diretório simbólico inesperado: "
                                + current
                );
            }

            if (current.exists() && !current.isDirectory()) {
                throw new IOException(
                        "Não é um diretório: " + current
                );
            }

            if (!current.exists() && !current.mkdir()) {
                throw new IOException(
                        "Não foi possível criar: " + current
                );
            }
        }
    }

    private void checkFreeSpace(File directory)
            throws IOException {

        StatFs stat = new StatFs(
                directory.getAbsolutePath()
        );

        long available = stat.getAvailableBytes();

        if (available < MIN_FREE_SPACE) {
            throw new IOException(
                    "Espaço insuficiente. Libere pelo menos 256 MB."
            );
        }
    }

    private void checkCancelled()
            throws IOException {

        if (cancelled || Thread.currentThread().isInterrupted()) {
            throw new IOException(
                    "Instalação cancelada."
            );
        }
    }

    public void cancel() {
        cancelled = true;
    }

    public void shutdown() {
        cancel();
        executor.shutdownNow();
    }

    private void deleteRecursively(File file)
            throws IOException {

        if (!file.exists()
                && !Files.isSymbolicLink(file.toPath())) {
            return;
        }

        if (Files.isSymbolicLink(file.toPath())
                || file.isFile()) {

            if (!file.delete()) {
                throw new IOException(
                        "Não foi possível apagar: " + file
                );
            }

            return;
        }

        File[] children = file.listFiles();

        if (children != null) {

            for (File child : children) {
                deleteRecursively(child);
            }
        }

        if (!file.delete()) {
            throw new IOException(
                    "Não foi possível apagar: " + file
            );
        }
    }

    private String formatSize(long bytes) {

        return String.format(
                java.util.Locale.US,
                "%.1f MB",
                bytes / (1024.0 * 1024.0)
        );
    }

    private String errorMessage(Exception e) {

        String message = e.getMessage();

        if (message == null || message.trim().isEmpty()) {
            return e.getClass().getSimpleName();
        }

        return message;
    }

    private void postProgress(
            Callback callback,
            String message,
            int percent
    ) {

        mainHandler.post(() ->
                callback.onProgress(message, percent)
        );
    }

    private void postSuccess(
            Callback callback,
            File rootfs
    ) {

        mainHandler.post(() ->
                callback.onSuccess(rootfs)
        );
    }

    private void postError(
            Callback callback,
            String error
    ) {

        mainHandler.post(() ->
                callback.onError(error)
        );
    }

    private static final class HardLinkEntry {

        final String name;
        final String target;
        final int mode;

        HardLinkEntry(
                String name,
                String target,
                int mode
        ) {

            this.name = name;
            this.target = target;
            this.mode = mode;
        }
    }
}
