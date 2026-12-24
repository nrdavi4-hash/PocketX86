package com.nrda.pocketx86;

import android.content.Context;
import java.io.File;
import java.util.Locale;

/**
 * Launcher de integração. Só inicia quando o runtime já está provisionado.
 * O EXE deve estar em armazenamento privado do app, não apenas em um content:// URI.
 */
public final class GameLauncher {
    public Process launch(Context context, String executablePath) throws Exception {
        File home = new File(context.getFilesDir(), "pocketx86");
        File exe = new File(executablePath);
        File box64 = new File(home, "bin/box64");
        File wine = new File(home, "wine/bin/wine");
        File rootfs = new File(home, "rootfs");
        File script = new File(home, "scripts/run-exe.sh");

        if (!exe.isFile() ||
            !exe.getName().toLowerCase(Locale.ROOT).endsWith(".exe")) {
            throw new IllegalArgumentException("Selecione um arquivo .exe válido.");
        }
        if (!box64.canExecute()) throw new IllegalStateException("Box64 não instalado/validado.");
        if (!wine.canExecute()) throw new IllegalStateException("Wine não instalado/validado.");
        if (!rootfs.isDirectory()) throw new IllegalStateException("RootFS ausente.");
        if (!script.isFile()) throw new IllegalStateException("Script do launcher ausente.");

        ProcessBuilder pb = new ProcessBuilder(
                "/system/bin/sh", script.getAbsolutePath(), exe.getAbsolutePath());
        pb.directory(home);
        pb.redirectErrorStream(true);
        pb.environment().put("POCKETX86_HOME", home.getAbsolutePath());
        return pb.start();
    }
}
