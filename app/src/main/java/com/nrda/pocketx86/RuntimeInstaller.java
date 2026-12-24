
package com.nrda.pocketx86;

import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

public final class RuntimeInstaller {

    private RuntimeInstaller() {}

    private static final String[] SCRIPTS = {
            "common.sh",
            "run-exe.sh",
            "check-runtime.sh",
            "create-prefix.sh",
            "install-graphics.sh",
            "install-rootfs.sh"
    };

    public static File installScripts(Context context)
            throws IOException {

        File home = new File(
                context.getFilesDir(),
                "pocketx86"
        );

        File runtime = new File(home, "runtime");

        File scripts = new File(home, "scripts");

        File[] directories = {
                scripts,
                new File(runtime, "bin"),
                new File(runtime, "rootfs"),
                new File(home, "games"),
                new File(home, "prefixes/default"),
                new File(home, "dxvk/x64"),
                new File(home, "vkd3d/x64")
        };

        for (File directory : directories) {
            if (!directory.exists() && !directory.mkdirs()) {
                throw new IOException(
                        "Falha criando diretório: " + directory
                );
            }
        }

        for (String name : SCRIPTS) {

            File target = new File(scripts, name);

            copyAsset(
                    context,
                    "pocketx86/scripts/" + name,
                    target
            );

            if (!target.setExecutable(true, true)
                    && !target.canExecute()) {

                throw new IOException(
                        "Falha ao liberar execução: " + name
                );
            }
        }

        return home;
    }

    private static void copyAsset(
            Context context,
            String asset,
            File target
    ) throws IOException {

        File parent = target.getParentFile();

        if (parent != null &&
                !parent.exists() &&
                !parent.mkdirs()) {

            throw new IOException(
                    "Falha criando diretório: " + parent
            );
        }

        try (
                InputStream input =
                        context.getAssets().open(asset);

                FileOutputStream output =
                        new FileOutputStream(target)
        ) {

            byte[] buffer = new byte[8192];

            int length;

            while ((length = input.read(buffer)) != -1) {
                output.write(buffer, 0, length);
            }

            output.flush();
        }
    }
}
