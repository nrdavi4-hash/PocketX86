
package com.nrda.pocketx86;

import android.content.Context;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;

public final class RuntimeInstaller {

    private static final String TAG = "PocketX86";

    private static final String ASSET_BASE =
            "pocketx86/";

    private static final String[] SCRIPTS = {
            "common.sh",
            "run-exe.sh",
            "check-runtime.sh",
            "create-prefix.sh",
            "install-graphics.sh",
            "install-rootfs.sh",
            "fix-rootfs.sh"
    };

    private RuntimeInstaller() {
    }

    public static void install(Context context) throws IOException {
        File home = new File(
                context.getFilesDir(),
                "pocketx86"
        );

        createDirectory(home);

        File scriptsDir = new File(home, "scripts");
        File runtimeDir = new File(home, "runtime");
        File rootfsDir = new File(runtimeDir, "rootfs");
        File binDir = new File(runtimeDir, "bin");
        File gamesDir = new File(home, "games");
        File prefixesDir = new File(home, "prefixes");
        File defaultPrefix = new File(prefixesDir, "default");
        File dxvkDir = new File(home, "dxvk/x64");
        File vkd3dDir = new File(home, "vkd3d/x64");

        createDirectory(scriptsDir);
        createDirectory(runtimeDir);
        createDirectory(rootfsDir);
        createDirectory(binDir);
        createDirectory(gamesDir);
        createDirectory(prefixesDir);
        createDirectory(defaultPrefix);
        createDirectory(dxvkDir);
        createDirectory(vkd3dDir);

        copyScripts(context, scriptsDir);

        verifyProot(context);

        Log.i(TAG, "Runtime PocketX86 preparado.");
        Log.i(TAG, "Diretório: " + home.getAbsolutePath());
    }

    private static void copyScripts(
            Context context,
            File destination
    ) throws IOException {

        for (String script : SCRIPTS) {
            File output = new File(destination, script);

            copyAsset(
                    context,
                    ASSET_BASE + "scripts/" + script,
                    output
            );

            boolean executable = output.setExecutable(true, false);

            Log.i(
                    TAG,
                    "Script instalado: " + script +
                            " | executável: " + executable
            );
        }
    }

    private static void copyAsset(
            Context context,
            String assetPath,
            File output
    ) throws IOException {

        File parent = output.getParentFile();

        if (parent != null) {
            createDirectory(parent);
        }

        try (
                InputStream input =
                        context.getAssets().open(assetPath);

                FileOutputStream out =
                        new FileOutputStream(output)
        ) {
            byte[] buffer = new byte[8192];
            int length;

            while ((length = input.read(buffer)) != -1) {
                out.write(buffer, 0, length);
            }

            out.flush();
        }

        Log.i(TAG, "Copiado: " + assetPath);
    }

    private static void createDirectory(File directory)
            throws IOException {

        if (!directory.exists() && !directory.mkdirs()) {
            throw new IOException(
                    "Não foi possível criar: " +
                            directory.getAbsolutePath()
            );
        }

        if (!directory.isDirectory()) {
            throw new IOException(
                    "O caminho não é uma pasta: " +
                            directory.getAbsolutePath()
            );
        }
    }

    private static void verifyProot(Context context) {
        File proot = new File(
                context.getApplicationInfo().nativeLibraryDir,
                "libproot.so"
        );

        if (proot.isFile() && proot.canExecute()) {
            Log.i(TAG, "PRoot ARM64 encontrado: " +
                    proot.getAbsolutePath());
        } else {
            Log.e(TAG, "PRoot ARM64 ausente ou sem permissão: " +
                    proot.getAbsolutePath());
        }
    }

    public static File getHome(Context context) {
        return new File(
                context.getFilesDir(),
                "pocketx86"
        );
    }

    public static File getRootfs(Context context) {
        return new File(
                getHome(context),
                "runtime/rootfs"
        );
    }

    public static File getScripts(Context context) {
        return new File(
                getHome(context),
                "scripts"
        );
    }

    public static boolean isInstalled(Context context) {
        File home = getHome(context);

        File rootfs = new File(
                home,
                "runtime/rootfs"
        );

        File runScript = new File(
                home,
                "scripts/run-exe.sh"
        );

        File fixScript = new File(
                home,
                "scripts/fix-rootfs.sh"
        );

        return home.isDirectory()
                && rootfs.isDirectory()
                && runScript.isFile()
                && fixScript.isFile();
    }
}
