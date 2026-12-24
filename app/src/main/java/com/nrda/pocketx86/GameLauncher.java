
package com.nrda.pocketx86;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class GameLauncher {

    public interface Callback {
        void onStarted(String message);
        void onError(String error);
        void onOutput(String output);
        void onFinished(int exitCode);
    }

    private final Context context;
    private final ExecutorService executor =
            Executors.newSingleThreadExecutor();
    private final Handler mainHandler =
            new Handler(Looper.getMainLooper());

    private Process runningProcess;

    public GameLauncher(Context context) {
        this.context = context.getApplicationContext();
    }

    public void launch(File exe, Callback callback) {
        executor.execute(() -> {
            try {
                File home = new File(
                        context.getFilesDir(), "pocketx86");

                File runtime = new File(home, "runtime");
                File rootfs = new File(runtime, "rootfs");
                File proot = new File(runtime, "bin/proot");
                File script = new File(home, "scripts/run-exe.sh");

                if (!exe.exists() || !exe.isFile()) {
                    throw new Exception("Arquivo EXE não encontrado.");
                }

                if (!rootfs.isDirectory()) {
                    throw new Exception("RootFS não instalado.");
                }

                if (!proot.canExecute()) {
                    throw new Exception("PRoot ausente ou sem permissão.");
                }

                if (!script.exists()) {
                    throw new Exception("run-exe.sh não encontrado.");
                }

                File gameDir = exe.getParentFile();

                List<String> command = new ArrayList<>();
                command.add("/system/bin/sh");
                command.add(script.getAbsolutePath());
                command.add(exe.getAbsolutePath());

                ProcessBuilder builder = new ProcessBuilder(command);
                builder.directory(gameDir);
                builder.redirectErrorStream(true);

                builder.environment().put(
                        "POCKETX86_HOME", home.getAbsolutePath());

                builder.environment().put(
                        "POCKETX86_PREFIX",
                        new File(home, "prefixes/default").getAbsolutePath());

                builder.environment().put(
                        "POCKETX86_GAME_DIR",
                        gameDir.getAbsolutePath());

                builder.environment().put(
                        "POCKETX86_GAME_NAME", exe.getName());

                runningProcess = builder.start();

                mainHandler.post(() ->
                        callback.onStarted("Iniciando " + exe.getName()));

                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(
                                runningProcess.getInputStream()))) {

                    String line;

                    while ((line = reader.readLine()) != null) {
                        String output = line;
                        mainHandler.post(() ->
                                callback.onOutput(output));
                    }
                }

                int exitCode = runningProcess.waitFor();

                mainHandler.post(() ->
                        callback.onFinished(exitCode));

            } catch (Exception e) {
                mainHandler.post(() ->
                        callback.onError(e.getMessage()));
            }
        });
    }

    public void stop() {
        if (runningProcess != null) {
            runningProcess.destroy();
            runningProcess = null;
        }
    }

    public void shutdown() {
        stop();
        executor.shutdownNow();
    }
}
