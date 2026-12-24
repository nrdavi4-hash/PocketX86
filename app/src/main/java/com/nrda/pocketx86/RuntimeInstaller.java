
package com.nrda.pocketx86;

import android.content.Context;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

public final class RuntimeInstaller {

    private static final String TAG = "PocketX86";

    private static final String[] SCRIPTS = {
            "common.sh",
            "run-exe.sh",
            "check-runtime.sh",
            "create-prefix.sh",
            "install-graphics.sh",
            "install-rootfs.sh"
    };

    private RuntimeInstaller() {}

    public static File installScripts(Context context)
            throws IOException {

        File home = new File(
                context.getFilesDir(),
                "pocketx86"
        );

        File runtime = new File(home, "runtime");

        File scripts = new File(home, "scripts");

        File bin = new File(runtime, "bin");

        File rootfs = new File(runtime, "rootfs");

        File[] directories = {
                scripts,
                bin,
                rootfs,
                new File(home, "games"),
                new File(home, "prefixes/default"),
                new File(home, "dxvk/x64"),
                new File(home, "vkd3d/x64")
        };

        for (File directory : directories) {

            if (!directory.exists() && !directory.mkdirs()) {
                throw new IOException(
                        "Falha criando diretório: "
                                + directory.getAbsolutePath()
                );
            }
        }

        // Instala os scripts
        for (String name : SCRIPTS) {

            File target = new File(scripts, name);

            copyAsset(
                    context,
                    "pocketx86/scripts/" + name,
                    target
            );

            makeExecutable(target);
        }

        // Copia o PRoot se o binário estiver nos assets.
        File proot = new File(bin, "proot");

        boolean prootCopied = copyAssetIfExists(
                context,
                "pocketx86/bin/proot",
                proot
        );

        if (prootCopied) {

            makeExecutable(proot);

            Log.i(TAG, "PRoot copiado: " + proot);

        } else {

            Log.w(
                    TAG,
                    "PRoot não encontrado em assets/pocketx86/bin/proot"
            );
        }

        Log.i(TAG, "Home: " + home.getAbsolutePath());
        Log.i(TAG, "RootFS: " + rootfs.getAbsolutePath());

        return home;
    }

    private static void makeExecutable(File file)
            throws IOException {

        boolean result = file.setExecutable(true, true);

        if (!result && !file.canExecute()) {

            throw new IOException(
                    "Não foi possível liberar execução: "
                            + file.getAbsolutePath()
            );
        }
    }

    private static boolean copyAssetIfExists(
            Context context,
            String asset,
            File target
    ) throws IOException {

        try {
            copyAsset(context, asset, target);
            return true;

        } catch (IOException e) {

            if (target.exists()) {
                target.delete();
            }

            Log.w(TAG, "Asset opcional ausente: " + asset);

            return false;
        }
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

    public static boolean isProotInstalled(Context context) {

        File proot = new File(
                context.getFilesDir(),
                "pocketx86/runtime/bin/proot"
        );

        return proot.isFile()
                && proot.canRead()
                && proot.canExecute();
    }

    public static boolean isRootfsInstalled(Context context) {

        File rootfs = new File(
                context.getFilesDir(),
                "pocketx86/runtime/rootfs"
        );

        File env = new File(
                rootfs,
                "usr/bin/env"
        );

        return rootfs.isDirectory() && env.isFile();
    }

    public static boolean isRuntimeReady(Context context) {

        return isProotInstalled(context)
                && isRootfsInstalled(context);
    }
}
