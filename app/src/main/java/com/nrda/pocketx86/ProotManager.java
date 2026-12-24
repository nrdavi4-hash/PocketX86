package com.nrda.pocketx86;

import android.content.Context;

import java.io.File;

public final class ProotManager {

    private ProotManager() {}

    public static File getProot(Context context) {
        return new File(
            context.getApplicationInfo().nativeLibraryDir,
            "libproot.so"
        );
    }

    public static File getLoader(Context context) {
        return new File(
            context.getApplicationInfo().nativeLibraryDir,
            "libproot-loader.so"
        );
    }

    public static boolean isInstalled(Context context) {
        File proot = getProot(context);
        File loader = getLoader(context);

        return proot.isFile()
                && proot.canRead()
                && proot.canExecute()
                && loader.isFile()
                && loader.canRead();
    }

    public static String getError(Context context) {
        if (!getProot(context).isFile()) {
            return "PRoot não encontrado no APK.";
        }

        if (!getLoader(context).isFile()) {
            return "PRoot loader não encontrado no APK.";
        }

        if (!getProot(context).canExecute()) {
            return "PRoot não pode ser executado.";
        }

        return "";
    }
}
