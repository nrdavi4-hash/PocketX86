
package com.nrda.pocketx86;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.Map;
import java.util.HashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class GameLauncher {

    public interface Callback {
        void onStarted(String message);
        void onOutput(String line);
        void onFinished(int exitCode);
        void onError(String error);
    }

    private final Context context;
    private final Handler handler =
            new Handler(Looper.getMainLooper());

    private final ExecutorService executor =
            Executors.newSingleThreadExecutor();

    private volatile Process process;

    public GameLauncher(Context context) {
        this.context = context.getApplicationContext();
    }

    private File getHome() {
        return RuntimeInstaller.getHome(context);
    }

    private File getRootfs() {
        return RuntimeInstaller.getRootfs(context);
    }

    private File getScript() {
        return new File(
                RuntimeInstaller.getScripts(context),
                "run-exe.sh"
        );
    }

    private File getProot() {
        return new File(
                context.getApplicationInfo().nativeLibraryDir,
                "libproot.so"
        );
    }

    private File getProotTmp() throws IOException {
        File dir = new File(context.getCacheDir(), "proot-tmp");

        if (!dir.exists() && !dir.mkdirs()) {
            throw new IOException("Não foi possível criar PROOT_TMP_DIR.");
        }

        if (!dir.isDirectory()) {
            throw new IOException("PROOT_TMP_DIR inválido.");
        }

        return dir;
    }

    public boolean validateRuntime() {
        File rootfs = getRootfs();
        File env = new File(rootfs, "usr/bin/env");
        File shell = new File(rootfs, "bin/sh");

        return getProot().isFile()
                && getProot().canExecute()
                && getScript().isFile()
                && rootfs.isDirectory()
                && env.exists()
                && shell.exists();
    }

    public Process launch(File exe, Callback callback)
            throws IOException {

        if (exe == null || !exe.isFile()) {
            throw new IOException("Arquivo EXE não encontrado.");
        }

        if (!validateRuntime()) {
            throw new IOException("Runtime incompleto ou PRoot ausente.");
        }

        File script = getScript();

        ProcessBuilder builder = new ProcessBuilder(
                "/system/bin/sh",
                script.getAbsolutePath(),
                exe.getAbsolutePath()
        );

        Map<String, String> env = builder.environment();

        env.put("POCKETX86_HOME", getHome().getAbsolutePath());
        env.put("POCKETX86_GAME_DIR", exe.getParent());
        env.put("POCKETX86_GAME_NAME", exe.getName());
        env.put("POCKETX86_PROOT", getProot().getAbsolutePath());
        env.put("PROOT_TMP_DIR", getProotTmp().getAbsolutePath());

        builder.directory(getHome());
        builder.redirectErrorStream(true);

        process = builder.start();

        Process running = process;

        if (callback != null) {
            callback.onStarted("Processo iniciado.");

            executor.execute(() -> readOutput(running, callback));
        }

        return running;
    }

    private void readOutput(Process running, Callback callback) {
        try (
                BufferedReader reader = new BufferedReader(
                        new InputStreamReader(running.getInputStream())
                )
        ) {
            String line;

            while ((line = reader.readLine()) != null) {
                handler.post(() -> callback.onOutput(line));
            }

            int code = running.waitFor();

            handler.post(() -> callback.onFinished(code));

        } catch (Exception e) {
            handler.post(() -> callback.onError(e.getMessage()));
        }
    }

    public void stop() {
        Process current = process;

        if (current != null && current.isAlive()) {
            current.destroy();
        }
    }

    public void shutdown() {
        stop();
        executor.shutdownNow();
    }
}
