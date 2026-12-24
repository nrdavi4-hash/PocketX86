package com.nrda.pocketx86;

import android.content.Context;

import java.io.File;

/**
 * Detecta o estado do runtime no armazenamento privado do app.
 * Usado pela MainActivity e SettingsActivity.
 */
public final class RuntimeStatus {

    public final boolean hasRootfs;
    public final boolean hasProot;
    public final boolean hasBox64;
    public final boolean hasWine;
    public final boolean hasDxvk;
    public final boolean hasVkd3d;
    public final File home;

    public RuntimeStatus(Context context) {
        home = new File(context.getFilesDir(), "pocketx86");

        hasRootfs = exists(home, "runtime/rootfs/usr/bin/env")
                || exists(home, "rootfs/usr/bin/env");

        hasProot = canExec(home, "runtime/bin/proot")
                || canExec(home, "bin/proot");

        hasBox64 = exists(home, "runtime/rootfs/usr/bin/box64")
                || exists(home, "rootfs/usr/bin/box64");

        hasWine = exists(home, "runtime/rootfs/opt/wine/bin/wine")
                || exists(home, "rootfs/opt/wine/bin/wine");

        hasDxvk = new File(home, "dxvk/x64").isDirectory();
        hasVkd3d = new File(home, "vkd3d/x64").isDirectory();
    }

    public boolean isReady() {
        return hasRootfs && hasProot && hasBox64 && hasWine;
    }

    public boolean isPartial() {
        return !isReady() && (hasRootfs || hasProot || hasBox64 || hasWine);
    }

    /** Texto curto para a barra de status. */
    public String shortStatus() {
        if (isReady()) {
            return "● Runtime pronto — pode tentar rodar jogos";
        }
        if (isPartial()) {
            return "◐ Runtime incompleto — " + missingList();
        }
        return "○ Runtime não instalado — biblioteca funciona, jogos não";
    }

    /** Cor ARGB para o texto de status. */
    public int statusColor() {
        if (isReady()) return 0xFF3FB950;
        if (isPartial()) return 0xFFF0883E;
        return 0xFFF85149;
    }

    public String detailedReport() {
        StringBuilder sb = new StringBuilder();
        sb.append("RootFS : ").append(hasRootfs ? "OK" : "AUSENTE").append('\n');
        sb.append("PRoot  : ").append(hasProot ? "OK" : "AUSENTE").append('\n');
        sb.append("Box64  : ").append(hasBox64 ? "OK" : "AUSENTE").append('\n');
        sb.append("Wine   : ").append(hasWine ? "OK" : "AUSENTE").append('\n');
        sb.append("DXVK   : ").append(hasDxvk ? "OK" : "opcional").append('\n');
        sb.append("VKD3D  : ").append(hasVkd3d ? "OK" : "opcional").append('\n');
        sb.append("\nPasta:\n").append(home.getAbsolutePath());
        return sb.toString();
    }

    private String missingList() {
        StringBuilder sb = new StringBuilder();
        if (!hasRootfs) sb.append("RootFS ");
        if (!hasProot) sb.append("PRoot ");
        if (!hasBox64) sb.append("Box64 ");
        if (!hasWine) sb.append("Wine ");
        return sb.toString().trim();
    }

    private static boolean exists(File home, String rel) {
        return new File(home, rel).isFile();
    }

    private static boolean canExec(File home, String rel) {
        File f = new File(home, rel);
        return f.isFile() && f.canExecute();
    }
}
