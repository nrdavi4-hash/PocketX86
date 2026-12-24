package com.nrda.pocketx86;

import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * Copia os scripts do runtime dos assets para o armazenamento privado do app.
 * Não baixa binários de terceiros — o rootfs/Box64/Wine devem ser provisionados
 * por um instalador separado e validado.
 */
public final class RuntimeInstaller {

    private RuntimeInstaller() {}

    private static final String[] SCRIPTS = {
            "run-exe.sh",
            "common.sh",
            "check-runtime.sh",
            "create-prefix.sh"
    };

    public static File installScripts(Context context) throws IOException {
        File home = new File(context.getFilesDir(), "pocketx86");
        File scripts = new File(home, "scripts");
        if (!scripts.exists() && !scripts.mkdirs()) {
            throw new IOException("Não foi possível criar diretório de scripts.");
        }

        // Pastas padrão
        new File(home, "games").mkdirs();
        new File(home, "prefixes/default").mkdirs();
        new File(home, "dxvk").mkdirs();
        new File(home, "vkd3d").mkdirs();

        for (String name : SCRIPTS) {
            File target = new File(scripts, name);
            try {
                copyAsset(context, "pocketx86/scripts/" + name, target);
                target.setExecutable(true, true);
            } catch (IOException e) {
                // Alguns scripts podem não existir ainda — não quebra tudo
                if ("run-exe.sh".equals(name) || "common.sh".equals(name)) {
                    throw e;
                }
            }
        }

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
            while ((n = in.read(buffer)) != -1) {
                out.write(buffer, 0, n);
            }
        }
    }
}
