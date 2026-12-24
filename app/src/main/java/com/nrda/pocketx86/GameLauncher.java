
package com.nrda.pocketx86;

import android.content.Context;
import java.io.File;

public final class GameLauncher {

    public Process launch(
            Context context,
            String executablePath) throws Exception {

        File home = new File(
                context.getFilesDir(), "pocketx86");

        File exe = new File(executablePath);

        File rootfs = new File(home, "rootfs");
        File proot = new File(home, "runtime/bin/proot");

        File box64 = new File(
                rootfs, "usr/bin/box64");

        File wine = new File(
                rootfs, "opt/wine/bin/wine");

        File script = new File(
                home, "scripts/run-exe.sh");

        if (!exe.isFile()) {
            throw new Exception("Arquivo EXE não encontrado.");
        }

        if (!proot.canExecute()) {
            throw new Exception("PRoot não instalado.");
        }

        if (!new File(rootfs, "usr/bin/env").isFile()) {
            throw new Exception("RootFS Ubuntu não instalado.");
        }

        if (!box64.isFile()) {
            throw new Exception("Box64 não encontrado no RootFS.");
        }

        if (!wine.isFile()) {
            throw new Exception("Wine não encontrado no RootFS.");
        }

        if (!script.isFile()) {
            throw new Exception("Script run-exe.sh ausente.");
        }

        ProcessBuilder builder = new ProcessBuilder(
                "/system/bin/sh",
                script.getAbsolutePath(),
                exe.getAbsolutePath()
        );

        builder.directory(home);
        builder.redirectErrorStream(true);

        builder.environment().put(
                "POCKETX86_HOME",
                home.getAbsolutePath()
        );

        return builder.start();
    }
}
