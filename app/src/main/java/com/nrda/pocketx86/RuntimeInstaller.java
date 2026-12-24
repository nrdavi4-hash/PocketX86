package com.nrda.pocketx86;

import android.content.Context;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.IOException;

/**
 * Prepara a estrutura privada e copia scripts empacotados em assets/pocketx86/scripts.
 * Não baixa nem fabrica binários de terceiros. O runtime deve ser provisionado
 * por um instalador separado e validado antes de habilitar o launcher.
 */
public final class RuntimeInstaller {
    private RuntimeInstaller() {}

    public static File installScripts(Context context) throws IOException {
        File home = new File(context.getFilesDir(), "pocketx86");
        File scripts = new File(home, "scripts");
        if (!scripts.exists() && !scripts.mkdirs()) {
            throw new IOException("Não foi possível criar diretório do runtime.");
        }
        copyAsset(context, "pocketx86/scripts/run-exe.sh",
                new File(scripts, "run-exe.sh"));
        copyAsset(context, "pocketx86/scripts/check-runtime.sh",
                new File(scripts, "check-runtime.sh"));
        copyAsset(context, "pocketx86/scripts/common.sh",
                new File(scripts, "common.sh"));
        new File(scripts, "run-exe.sh").setExecutable(true, true);
        new File(scripts, "check-runtime.sh").setExecutable(true, true);
        new File(scripts, "common.sh").setReadable(true, true);
        return home;
    }

    private static void copyAsset(Context context, String asset, File target)
            throws IOException {
        File parent = target.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new IOException("Falha criando " + parent);
        }
        try (InputStream in = context.getAssets().open(asset);
             FileOutputStream out = new FileOutputStream(target)) {
            byte[] buffer = new byte[8192];
            int n;
            while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
        }
    }
}
