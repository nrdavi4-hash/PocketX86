package com.nrda.pocketx86;

import android.content.Context;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Lança um jogo Windows via proot + Box64 + Wine.
 * Aceita configurações por jogo (presets, DXVK, resolução, env extras).
 */
public final class GameLauncher {

    public Process launch(Context context, Game game) throws Exception {
        File home = new File(context.getFilesDir(), "pocketx86");

        File rootfs = resolveRootfs(home);
        File proot = resolveProot(home);
        File box64 = new File(rootfs, "usr/bin/box64");
        File wine = new File(rootfs, "opt/wine/bin/wine");
        File script = new File(home, "scripts/run-exe.sh");

        // Validações claras (mensagens amigáveis)
        if (!game.isValid()) {
            throw new Exception("Arquivo EXE não encontrado: " + game.exePath);
        }
        if (!proot.canExecute()) {
            throw new Exception("PRoot não instalado. Instale o runtime primeiro.");
        }
        if (!new File(rootfs, "usr/bin/env").isFile()) {
            throw new Exception("RootFS não encontrado. Instale o runtime primeiro.");
        }
        if (!box64.isFile()) {
            throw new Exception("Box64 não encontrado no RootFS.");
        }
        if (!wine.isFile()) {
            throw new Exception("Wine não encontrado no RootFS.");
        }
        if (!script.isFile()) {
            throw new Exception("Script run-exe.sh ausente. Reinstale os scripts.");
        }
        script.setExecutable(true, true);

        File prefix = new File(home, "prefixes/" + game.prefixName);
        if (!prefix.exists() && !prefix.mkdirs()) {
            throw new Exception("Não foi possível criar o prefixo Wine.");
        }

        List<String> cmd = new ArrayList<>();
        cmd.add("/system/bin/sh");
        cmd.add(script.getAbsolutePath());
        cmd.add(game.exePath);

        ProcessBuilder builder = new ProcessBuilder(cmd);
        builder.directory(home);
        builder.redirectErrorStream(true);

        Map<String, String> env = builder.environment();
        env.put("POCKETX86_HOME", home.getAbsolutePath());
        env.put("POCKETX86_PREFIX", prefix.getAbsolutePath());
        env.put("POCKETX86_GAME_DIR", game.workingDir != null ? game.workingDir : new File(game.exePath).getParent());
        env.put("POCKETX86_GAME_NAME", new File(game.exePath).getName());

        // --- Box64 presets (inspirados no Winlator) ---
        applyBox64Preset(env, game.box64Preset);

        // --- Graphics backend ---
        switch (game.graphicsBackend) {
            case DXVK:
                env.put("POCKETX86_DXVK", "1");
                env.put("POCKETX86_VKD3D", "0");
                break;
            case VKD3D:
                env.put("POCKETX86_DXVK", "0");
                env.put("POCKETX86_VKD3D", "1");
                break;
            default: // WINE_D3D
                env.put("POCKETX86_DXVK", "0");
                env.put("POCKETX86_VKD3D", "0");
                break;
        }

        // --- Resolução ---
        if (game.resolutionWidth > 0 && game.resolutionHeight > 0) {
            env.put("POCKETX86_WIDTH", String.valueOf(game.resolutionWidth));
            env.put("POCKETX86_HEIGHT", String.valueOf(game.resolutionHeight));
        }

        if (game.forceFullscreen) {
            env.put("POCKETX86_FULLSCREEN", "1");
        }

        // --- Variáveis extras do usuário ---
        if (game.extraEnv != null && !game.extraEnv.trim().isEmpty()) {
            for (String pair : game.extraEnv.split(";")) {
                String[] kv = pair.split("=", 2);
                if (kv.length == 2) {
                    env.put(kv[0].trim(), kv[1].trim());
                }
            }
        }

        if (game.extraArgs != null && !game.extraArgs.trim().isEmpty()) {
            env.put("POCKETX86_EXTRA_ARGS", game.extraArgs.trim());
        }

        // Logs controlados
        SettingsManager settings = new SettingsManager(context);
        env.put("BOX64_LOG", settings.isBox64Log() ? "1" : "0");
        env.put("WINEDEBUG", settings.isWineDebug() ? "+relay,+seh" : "-all");

        return builder.start();
    }

    private void applyBox64Preset(Map<String, String> env, Game.Box64Preset preset) {
        // Valores baseados nas práticas comuns da comunidade Box64 / Winlator
        switch (preset) {
            case PERFORMANCE:
                env.put("BOX64_DYNAREC", "1");
                env.put("BOX64_DYNAREC_FASTNAN", "1");
                env.put("BOX64_DYNAREC_FASTROUND", "1");
                env.put("BOX64_DYNAREC_STRONGMEM", "0");
                env.put("BOX64_DYNAREC_CALLRET", "1");
                env.put("BOX64_DYNAREC_X87DOUBLE", "0");
                env.put("BOX64_MAXCPU", "4");
                break;
            case STABILITY:
                env.put("BOX64_DYNAREC", "1");
                env.put("BOX64_DYNAREC_FASTNAN", "0");
                env.put("BOX64_DYNAREC_FASTROUND", "0");
                env.put("BOX64_DYNAREC_STRONGMEM", "1");
                env.put("BOX64_DYNAREC_CALLRET", "0");
                env.put("BOX64_DYNAREC_X87DOUBLE", "1");
                env.put("BOX64_MAXCPU", "2");
                break;
            case COMPATIBILITY:
                env.put("BOX64_DYNAREC", "0"); // interpretador (mais lento, mais estável)
                env.put("BOX64_DYNAREC_STRONGMEM", "1");
                env.put("BOX64_MAXCPU", "1");
                break;
        }
    }

    private File resolveRootfs(File home) {
        // Aceita as duas layouts que o projeto já usou
        File a = new File(home, "runtime/rootfs");
        if (a.isDirectory()) return a;
        return new File(home, "rootfs");
    }

    private File resolveProot(File home) {
        File a = new File(home, "runtime/bin/proot");
        if (a.isFile()) return a;
        return new File(home, "bin/proot");
    }
}
