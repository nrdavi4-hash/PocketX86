package com.nrda.pocketx86;

import android.content.Context;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Minimal safe process launcher for PocketX86's private runtime directory.
 * The runtime/rootfs must already be provisioned by a separate, verified installer.
 */
public final class RuntimeCommand {
    private RuntimeCommand() {}

    public static Process startExe(Context context, String exePath) throws Exception {
        File home = new File(context.getFilesDir(), "pocketx86");
        File script = new File(home, "scripts/run-exe.sh");
        File exe = new File(exePath);

        if (!script.isFile() || !exe.isFile()) {
            throw new IllegalStateException("Script do runtime ou EXE não encontrado.");
        }
        if (!exe.getName().toLowerCase(java.util.Locale.ROOT).endsWith(".exe")) {
            throw new IllegalArgumentException("Selecione um arquivo .exe.");
        }

        // Ensure scripts are executable after copying into app-private storage.
        if (!script.setExecutable(true, true)) {
            throw new IllegalStateException("Não foi possível habilitar execução do script.");
        }

        List<String> command = new ArrayList<>();
        command.add("/system/bin/sh");
        command.add(script.getAbsolutePath());
        command.add(exe.getAbsolutePath());

        ProcessBuilder builder = new ProcessBuilder(command);
        builder.directory(home);
        builder.redirectErrorStream(true);
        builder.environment().put("POCKETX86_HOME", home.getAbsolutePath());
        return builder.start();
    }
}
