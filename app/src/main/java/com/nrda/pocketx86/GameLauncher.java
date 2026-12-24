
package com.nrda.pocketx86;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.Map;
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
    private final Handler handler;
    private final ExecutorService executor;

    private volatile Process currentProcess;

    public GameLauncher(Context context) {
        this.context = context.getApplicationContext();
        this.handler = new Handler(Looper.getMainLooper());
        this.executor = Executors.newSingleThreadExecutor();
    }

    // --------------------------------------------------
    // CAMINHOS
    // --------------------------------------------------

    private File getHome() {
        return new File(context.getFilesDir(), "pocketx86");
    }

    private File getRootfs() {
        return new File(
                getHome(),
                "runtime/rootfs"
        );
    }

    private File getScripts() {
        return new File(
                getHome(),
                "scripts"
        );
    }

    private File getRunScript() {
        return new File(
                getScripts(),
                "run-exe.sh"
        );
    }

    private File getProot() {
        return new File(
                context.getApplicationInfo().nativeLibraryDir,
                "libproot.so"
        );
    }

    // --------------------------------------------------
    // VERIFICAR RUNTIME
    // --------------------------------------------------

    public boolean validateRuntime() {

        File home = getHome();
        File rootfs = getRootfs();
        File proot = getProot();
        File script = getRunScript();

        if (!home.exists()) {
            return false;
        }

        if (!rootfs.exists() || !rootfs.isDirectory()) {
            return false;
        }

        if (!new File(rootfs, "usr/bin/env").exists()) {
            return false;
        }

        if (!new File(rootfs, "bin/sh").exists()
                && !new File(rootfs, "usr/bin/sh").exists()) {
            return false;
        }

        if (!proot.exists() || !proot.isFile()) {
            return false;
        }

        if (!script.exists() || !script.isFile()) {
            return false;
        }

        return true;
    }

    // --------------------------------------------------
    // INICIAR JOGO
    // --------------------------------------------------

    public Process launch(File gameFile, Callback callback) {

        if (gameFile == null || !gameFile.exists()) {
            notifyError(callback, "Arquivo do jogo não encontrado.");
            return null;
        }

        if (!gameFile.isFile()) {
            notifyError(callback, "O caminho do jogo não é um arquivo.");
            return null;
        }

        if (!validateRuntime()) {
            notifyError(
                    callback,
                    "Runtime incompleto. Verifique o PRoot, RootFS e scripts."
            );
            return null;
        }

        if (currentProcess != null && currentProcess.isAlive()) {
            notifyError(callback, "Já existe um jogo em execução.");
            return null;
        }

        try {
            File home = getHome();
            File rootfs = getRootfs();
            File proot = getProot();
            File script = getRunScript();

            File tempDirectory = new File(
                    context.getCacheDir(),
                    "proot-tmp"
            );

            if (!tempDirectory.exists()
                    && !tempDirectory.mkdirs()) {
                notifyError(
                        callback,
                        "Não foi possível criar a pasta temporária do PRoot."
                );
                return null;
            }

            String tempPath = tempDirectory.getAbsolutePath();

            String[] command = {
                    "/system/bin/sh",
                    script.getAbsolutePath(),
                    gameFile.getAbsolutePath()
            };

            ProcessBuilder builder = new ProcessBuilder(command);

            builder.directory(home);
            builder.redirectErrorStream(true);

            Map<String, String> env = builder.environment();

            env.put("POCKETX86_HOME", home.getAbsolutePath());
            env.put("POCKETX86_ROOTFS", rootfs.getAbsolutePath());
            env.put("POCKETX86_GAME_DIR", gameFile.getParent());
            env.put("POCKETX86_GAME_NAME", gameFile.getName());
            env.put("POCKETX86_PROOT", proot.getAbsolutePath());
            env.put("PROOT_TMP_DIR", tempPath);

            Process process = builder.start();

            currentProcess = process;

            handler.post(() ->
                    callback.onStarted("Processo iniciado.")
            );

            executor.execute(() ->
                    readOutput(process, callback)
            );

            return process;

        } catch (Exception e) {

            String message = e.getMessage();

            if (message == null) {
                message = "Erro desconhecido ao iniciar o jogo.";
            }

            notifyError(callback, message);
            return null;
        }
    }

    // --------------------------------------------------
    // LER SAÍDA DO PROCESSO
    // --------------------------------------------------

    private void readOutput(Process running, Callback callback) {

        try (
                BufferedReader reader = new BufferedReader(
                        new InputStreamReader(
                                running.getInputStream()
                        )
                )
        ) {

            String line;

            while ((line = reader.readLine()) != null) {

                // Variável final para uso dentro da lambda.
                final String outputLine = line;

                handler.post(() ->
                        callback.onOutput(outputLine)
                );
            }

            int exitCode = running.waitFor();

            if (currentProcess == running) {
                currentProcess = null;
            }

            handler.post(() ->
                    callback.onFinished(exitCode)
            );

        } catch (IOException e) {

            notifyError(
                    callback,
                    "Erro ao ler saída do processo: " + e.getMessage()
            );

        } catch (InterruptedException e) {

            Thread.currentThread().interrupt();

            notifyError(
                    callback,
                    "Leitura do processo interrompida."
            );
        }
    }

    // --------------------------------------------------
    // PARAR JOGO
    // --------------------------------------------------

    public void stop() {

        Process process = currentProcess;

        if (process != null) {

            process.destroy();

            if (process.isAlive()) {
                process.destroyForcibly();
            }

            currentProcess = null;
        }
    }

    // --------------------------------------------------
    // ESTADO
    // --------------------------------------------------

    public boolean isRunning() {

        Process process = currentProcess;

        return process != null && process.isAlive();
    }

    // --------------------------------------------------
    // ERROS
    // --------------------------------------------------

    private void notifyError(
            Callback callback,
            String message
    ) {

        if (callback != null) {
            handler.post(() ->
                    callback.onError(message)
            );
        }
    }

    // --------------------------------------------------
    // ENCERRAR
    // --------------------------------------------------

    public void shutdown() {

        stop();

        executor.shutdownNow();
    }
}
