
package com.nrda.pocketx86;

import android.content.Context;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class GameLauncher {

    public Process launch(Context context, Game game) throws Exception {

        if (game == null || !game.isValid()) {
            throw new Exception("Arquivo EXE inválido ou não encontrado.");
        }

        File home = new File(context.getFilesDir(), "pocketx86");

        File rootfs = resolveRootfs(home);
        File proot = resolveProot(home);

        File box64 = new File(rootfs, "usr/bin/box64");

        if (!box64.isFile()) {
            box64 = new File(rootfs, "usr/local/bin/box64");
        }

        File wine = new File(rootfs, "opt/wine/bin/wine");
        File script = new File(home, "scripts/run-exe.sh");

        if (!proot.canExecute()) {
            throw new Exception("PRoot ausente ou sem permissão.");
        }

        if (!new File(rootfs, "usr/bin/env").isFile()) {
            throw new Exception("RootFS inválido ou incompleto.");
        }

        if (!box64.isFile()) {
            throw new Exception("Box64 não encontrado.");
        }

        if (!wine.isFile()) {
            throw new Exception("Wine não encontrado.");
        }

        if (!script.isFile()) {
            throw new Exception("run-exe.sh não encontrado.");
        }

        if (!script.setExecutable(true, true) && !script.canExecute()) {
            throw new Exception("Não foi possível executar run-exe.sh.");
        }

        String prefixName = game.prefixName;

        if (prefixName == null || prefixName.trim().isEmpty()) {
            prefixName = "default";
        }

        if (prefixName.contains("/") || prefixName.contains("..")) {
            throw new Exception("Nome de prefixo inválido.");
        }

        File prefix = new File(home, "prefixes/" + prefixName);

        if (!prefix.exists() && !prefix.mkdirs()) {
            throw new Exception("Não foi possível criar o prefixo Wine.");
        }

        File exe = new File(game.exePath);

        File gameDir = game.workingDir != null
                ? new File(game.workingDir)
                : exe.getParentFile();

        if (gameDir == null || !gameDir.isDirectory()) {
            throw new Exception("Diretório do jogo inválido.");
        }

        List<String> command = new ArrayList<>();

        command.add("/system/bin/sh");
        command.add(script.getAbsolutePath());
        command.add(exe.getAbsolutePath());

        ProcessBuilder builder = new ProcessBuilder(command);

        builder.directory(home);
        builder.redirectErrorStream(true);

        Map<String, String> env = builder.environment();

        env.put("POCKETX86_HOME", home.getAbsolutePath());
        env.put("POCKETX86_PREFIX", prefix.getAbsolutePath());
        env.put("POCKETX86_GAME_DIR", gameDir.getAbsolutePath());
        env.put("POCKETX86_GAME_NAME", exe.getName());

        applyBox64Preset(env, game.box64Preset);

        switch (game.graphicsBackend) {

            case DXVK:
                env.put("POCKETX86_GRAPHICS", "DXVK");
                env.put("POCKETX86_DXVK", "1");
                env.put("POCKETX86_VKD3D", "0");
                break;

            case VKD3D:
                env.put("POCKETX86_GRAPHICS", "VKD3D");
                env.put("POCKETX86_DXVK", "0");
                env.put("POCKETX86_VKD3D", "1");
                break;

            default:
                env.put("POCKETX86_GRAPHICS", "WINE_D3D");
                env.put("POCKETX86_DXVK", "0");
                env.put("POCKETX86_VKD3D", "0");
                break;
        }

        if (game.resolutionWidth > 0 &&
                game.resolutionHeight > 0) {

            env.put("POCKETX86_WIDTH",
                    String.valueOf(game.resolutionWidth));

            env.put("POCKETX86_HEIGHT",
                    String.valueOf(game.resolutionHeight));
        }

        if (game.forceFullscreen) {
            env.put("POCKETX86_FULLSCREEN", "1");
        }

        if (game.extraEnv != null &&
                !game.extraEnv.trim().isEmpty()) {

            for (String pair : game.extraEnv.split(";")) {

                String[] kv = pair.split("=", 2);

                if (kv.length == 2) {
                    String key = kv[0].trim();

                    if (key.matches("[A-Za-z_][A-Za-z0-9_]*")) {
                        env.put(key, kv[1].trim());
                    }
                }
            }
        }

        SettingsManager settings = new SettingsManager(context);

        env.put("BOX64_LOG",
                settings.isBox64Log() ? "1" : "0");

        env.put("WINEDEBUG",
                settings.isWineDebug() ? "+relay,+seh" : "-all");

        return builder.start();
    }

    private void applyBox64Preset(
            Map<String, String> env,
            Game.Box64Preset preset) {

        if (preset == null) {
            preset = Game.Box64Preset.STABILITY;
        }

        switch (preset) {

            case PERFORMANCE:
                env.put("BOX64_DYNAREC", "1");
                env.put("BOX64_DYNAREC_FASTNAN", "1");
                env.put("BOX64_DYNAREC_FASTROUND", "1");
                env.put("BOX64_DYNAREC_STRONGMEM", "0");
                env.put("BOX64_DYNAREC_CALLRET", "1");
                env.put("BOX64_MAXCPU", "4");
                break;

            case STABILITY:
                env.put("BOX64_DYNAREC", "1");
                env.put("BOX64_DYNAREC_FASTNAN", "0");
                env.put("BOX64_DYNAREC_FASTROUND", "0");
                env.put("BOX64_DYNAREC_STRONGMEM", "1");
                env.put("BOX64_MAXCPU", "2");
                break;

            case COMPATIBILITY:
                env.put("BOX64_DYNAREC", "0");
                env.put("BOX64_DYNAREC_STRONGMEM", "1");
                env.put("BOX64_MAXCPU", "1");
                break;
        }
    }

    private File resolveRootfs(File home) {

        File runtimeRoot = new File(home, "runtime/rootfs");

        if (runtimeRoot.isDirectory()) {
            return runtimeRoot;
        }

        return new File(home, "rootfs");
    }

    private File resolveProot(File home) {

        File runtimeProot = new File(home, "runtime/bin/proot");

        if (runtimeProot.isFile()) {
            return runtimeProot;
        }

        return new File(home, "bin/proot");
    }
}
