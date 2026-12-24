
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
            "install-rootfs.sh",
            "fix-rootfs.sh",
            "install-box64.sh"
    };

    private RuntimeInstaller() {}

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

    public static File getBox64Installer(Context context) {
        return new File(
                getScripts(context),
                "install-box64.sh"
        );
    }

    public static File getBox64Binary(Context context) {
        return new File(
                getRootfs(context),
                "usr/bin/box64"
        );
    }

    public static void install(Context context)
            throws IOException {

        File home = getHome(context);

        createDir(home);
        createDir(new File(home, "runtime"));
        createDir(getRootfs(context));
        createDir(new File(home, "runtime/bin"));
        createDir(new File(home, "games"));
        createDir(new File(home, "prefixes/default"));
        createDir(new File(home, "dxvk/x64"));
        createDir(new File(home, "vkd3d/x64"));

        installScripts(context);

        verifyProot(context);

        Log.i(TAG, "Runtime instalado.");
    }

    public static void installScripts(Context context)
            throws IOException {

        File scripts = getScripts(context);

        createDir(scripts);

        for (String name : SCRIPTS) {

            File output = new File(scripts, name);

            try (
                    InputStream input =
                            context.getAssets().open(
                                    "pocketx86/scripts/" + name
                            );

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

            output.setReadable(true, false);
            output.setExecutable(true, false);

            Log.i(
                    TAG,
                    "Script instalado: " + name
            );
        }
    }

    public static boolean isBox64InstallerAvailable(
            Context context
    ) {

        File installer = getBox64Installer(context);

        return installer.isFile()
                && installer.length() > 0;
    }

    public static boolean isBox64Installed(
            Context context
    ) {

        File box64 = getBox64Binary(context);

        return box64.isFile()
                && box64.length() > 0;
    }

    private static void createDir(File dir)
            throws IOException {

        if (!dir.exists() && !dir.mkdirs()) {
            throw new IOException(
                    "Falha ao criar: " + dir
            );
        }

        if (!dir.isDirectory()) {
            throw new IOException(
                    "Não é uma pasta: " + dir
            );
        }
    }

    private static void verifyProot(Context context) {

        File proot = new File(
                context.getApplicationInfo().nativeLibraryDir,
                "libproot.so"
        );

        if (proot.isFile() && proot.canExecute()) {

            Log.i(
                    TAG,
                    "PRoot encontrado: " + proot
            );

        } else {

            Log.e(
                    TAG,
                    "PRoot ausente ou sem execução: " + proot
            );
        }
    }

    public static boolean isInstalled(Context context) {

        File rootfs = getRootfs(context);

        File run = new File(
                getScripts(context),
                "run-exe.sh"
        );

        File fix = new File(
                getScripts(context),
                "fix-rootfs.sh"
        );

        File box64Installer = getBox64Installer(context);

        return rootfs.isDirectory()
                && run.isFile()
                && fix.isFile()
                && box64Installer.isFile();
    }
}
