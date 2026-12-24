
package com.nrda.pocketx86;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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

    private volatile Process runningProcess;

    public GameLauncher(Context context) {
        if (context == null) {
            throw new IllegalArgumentException(
                    "Context não pode ser nulo."
            );
        }

        this.context = context.getApplicationContext();
    }

    private File getHome() {
        return new File(
                context.getFilesDir(),
                "pocketx86"
        );
    }

    /**
     * Localiza o executável PRoot ARM64.
     * O arquivo é empacotado como libproot.so,
     * mas seu conteúdo precisa ser um executável PRoot.
     */
    private File getProot() {
        File proot = new File(
                context.getApplicationInfo().nativeLibraryDir,
                "libproot.so"
        );

        if (!proot.isFile() || !proot.canExecute()) {
            return null;
        }

        return proot;
    }

    /**
     * Diretório temporário utilizado pelo PRoot.
     */
    private File getProotTmpDir() throws IOException {
        File dir = new File(
                context.getCacheDir(),
                "proot-tmp"
        );

        if (!dir.exists() && !dir.mkdirs()) {
            throw new IOException(
                    "Não foi possível criar PROOT_TMP_DIR."
            );
        }

        if (!dir.isDirectory()) {
            throw new IOException(
                    "PROOT_TMP_DIR inválido."
            );
        }

        return dir;
    }

    private void configureProot(
            Map<String, String> env
    ) throws IOException {

        File proot = getProot();

        if (proot == null) {
            throw new IOException(
                    "PRoot ARM64 não encontrado em nativeLibraryDir."
            );
        }

        File tmpDir = getProotTmpDir();

        env.put(
                "POCKETX86_PROOT",
                proot.getAbsolutePath()
        );

        env.put(
                "PROOT_TMP_DIR",
                tmpDir.getAbsolutePath()
        );
    }

    /**
     * Verifica se o runtime está instalado.
     */
    private void validateRuntime() throws IOException {

        File home = getHome();

        File script = new File(
                home,
                "scripts/run-exe.sh"
        );

        File rootfs = new File(
                home,
                "runtime/rootfs"
        );

        File env = new File(
                rootfs,
                "usr/bin/env"
        );

        if (!script.isFile()) {
            throw new IOException(
                    "run-exe.sh não encontrado."
            );
        }

        if (!rootfs.isDirectory() || !env.isFile()) {
            throw new IOException(
                    "RootFS Debian não encontrado ou inválido."
            );
        }

        if (getProot() == null) {
            throw new IOException(
                    "PRoot ARM64 ausente ou sem permissão. "
                    + "Verifique app/src/main/jniLibs/arm64-v8a/libproot.so."
            );
        }

        getProotTmpDir();
    }

    /**
     * Inicia um jogo usando o objeto Game.
     */
    public Process launch(
            Context ignored,
            Game game
    ) throws IOException {

        validateGame(game);
        validateRuntime();

        File home = getHome();

        File exe = new File(game.exePath);
        File gameDir = exe.getParentFile();

        if (gameDir == null) {
            throw new IOException(
                    "Diretório do jogo inválido."
            );
        }

        File prefix = new File(
                home,
                "prefixes/" + safePrefix(game.prefixName)
        );

        if (!prefix.exists() && !prefix.mkdirs()) {
            throw new IOException(
                    "Não foi possível criar o prefixo."
            );
        }

        File script = new File(
                home,
                "scripts/run-exe.sh"
        );

        List<String> command = new ArrayList<>();

        command.add("/system/bin/sh");
        command.add(script.getAbsolutePath());
        command.add(exe.getAbsolutePath());

        ProcessBuilder builder =
                new ProcessBuilder(command);

        builder.directory(gameDir);
        builder.redirectErrorStream(true);

        Map<String, String> env =
                builder.environment();

        configureProot(env);

        env.put(
                "POCKETX86_HOME",
                home.getAbsolutePath()
        );

        env.put(
                "POCKETX86_PREFIX",
                prefix.getAbsolutePath()
        );

        env.put(
                "POCKETX86_GAME_DIR",
                gameDir.getAbsolutePath()
        );

        env.put(
                "POCKETX86_GAME_NAME",
                exe.getName()
        );

        env.put(
                "POCKETX86_BOX64_PRESET",
                game.box64Preset == null
                        ? "PERFORMANCE"
                        : game.box64Preset.name()
        );

        env.put(
                "POCKETX86_GRAPHICS",
                game.graphicsBackend == null
                        ? "WINE_D3D"
                        : game.graphicsBackend.name()
        );

        env.put(
                "POCKETX86_WIDTH",
                String.valueOf(game.resolutionWidth)
        );

        env.put(
                "POCKETX86_HEIGHT",
                String.valueOf(game.resolutionHeight)
        );

        env.put(
                "POCKETX86_FULLSCREEN",
                String.valueOf(game.forceFullscreen)
        );

        if (game.extraEnv != null
                && !game.extraEnv.trim().isEmpty()) {

            env.put(
                    "POCKETX86_EXTRA_ENV",
                    game.extraEnv.trim()
            );
        }

        if (game.extraArgs != null
                && !game.extraArgs.trim().isEmpty()) {

            env.put(
                    "POCKETX86_EXTRA_ARGS",
                    game.extraArgs.trim()
            );
        }

        Process process = builder.start();

        runningProcess = process;

        return process;
    }

    /**
     * Inicia um EXE diretamente.
     */
    public void launch(
            File exe,
            Callback callback
    ) {

        if (callback == null) {
            return;
        }

        if (exe == null) {
            postError(callback, "Arquivo EXE inválido.");
            return;
        }

        executor.execute(() -> {

            try {

                if (!exe.isFile() || !exe.canRead()) {
                    throw new IOException(
                            "Arquivo EXE não encontrado."
                    );
                }

                validateRuntime();

                File home = getHome();

                File gameDir = exe.getParentFile();

                if (gameDir == null
                        || !gameDir.isDirectory()) {
                    throw new IOException(
                            "Diretório do jogo inválido."
                    );
                }

                File prefix = new File(
                        home,
                        "prefixes/default"
                );

                if (!prefix.exists() && !prefix.mkdirs()) {
                    throw new IOException(
                            "Não foi possível criar o prefixo."
                    );
                }

                File script = new File(
                        home,
                        "scripts/run-exe.sh"
                );

                ProcessBuilder builder =
                        new ProcessBuilder(
                                "/system/bin/sh",
                                script.getAbsolutePath(),
                                exe.getAbsolutePath()
                        );

                builder.directory(gameDir);
                builder.redirectErrorStream(true);

                Map<String, String> env =
                        builder.environment();

                configureProot(env);

                env.put(
                        "POCKETX86_HOME",
                        home.getAbsolutePath()
                );

                env.put(
                        "POCKETX86_PREFIX",
                        prefix.getAbsolutePath()
                );

                env.put(
                        "POCKETX86_GAME_DIR",
                        gameDir.getAbsolutePath()
                );

                env.put(
                        "POCKETX86_GAME_NAME",
                        exe.getName()
                );

                Process process = builder.start();

                runningProcess = process;

                mainHandler.post(() ->
                        callback.onStarted(
                                "Iniciando " + exe.getName()
                        )
                );

                try (
                        BufferedReader reader =
                                new BufferedReader(
                                        new InputStreamReader(
                                                process.getInputStream()
                                        )
                                )
                ) {

                    String line;

                    while ((line = reader.readLine()) != null) {
                        final String output = line;

                        mainHandler.post(() ->
                                callback.onOutput(output)
                        );
                    }
                }

                int exitCode = process.waitFor();

                runningProcess = null;

                mainHandler.post(() ->
                        callback.onFinished(exitCode)
                );

            } catch (InterruptedException e) {

                Thread.currentThread().interrupt();

                stop();

                postError(
                        callback,
                        "Inicialização interrompida."
                );

            } catch (Exception e) {

                runningProcess = null;

                postError(
                        callback,
                        errorMessage(e)
                );
            }
        });
    }

    private void validateGame(Game game)
            throws IOException {

        if (game == null
                || game.exePath == null
                || game.exePath.trim().isEmpty()) {

            throw new IOException("Jogo inválido.");
        }

        File exe = new File(game.exePath);

        if (!exe.isFile() || !exe.canRead()) {
            throw new IOException(
                    "EXE inexistente ou sem permissão de leitura."
            );
        }
    }

    private String safePrefix(String name) {

        if (name == null || name.trim().isEmpty()) {
            return "default";
        }

        String safe = name.replaceAll(
                "[^a-zA-Z0-9_-]",
                "_"
        );

        return safe.isEmpty()
                ? "default"
                : safe;
    }

    private void postError(
            Callback callback,
            String message
    ) {
        mainHandler.post(() ->
                callback.onError(message)
        );
    }

    private String errorMessage(Exception e) {

        String message = e.getMessage();

        return message == null
                || message.trim().isEmpty()
                ? e.getClass().getSimpleName()
                : message;
    }

    /**
     * Para o processo atual.
     */
    public void stop() {

        Process process = runningProcess;

        if (process != null) {
            process.destroy();
            runningProcess = null;
        }
    }

    /**
     * Encerra o executor.
     */
    public void shutdown() {

        stop();
        executor.shutdownNow();
    }
}
