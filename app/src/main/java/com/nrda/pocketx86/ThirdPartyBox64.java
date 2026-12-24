package com.nrda.pocketx86;

import android.content.Context;
import android.content.res.AssetManager;
import android.util.Log;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

public final class ThirdPartyBox64 {

    public static final String TAG = "ThirdPartyBox64";
    public static final String ASSET_BIN = "pocketx86/third_party/box64";

    private static final String[] ROOTFS_REL = {
            "usr/local/bin/box64",
            "usr/bin/box64"
    };

    private static final String[] THIRD_PARTY_REL = {
            "third_party/box64",
            "third_party/box64/box64",
            "third_party/box64/build/box64",
            "pocketx86/third_party/box64",
            "pocketx86/third_party/box64/box64"
    };

    private ThirdPartyBox64() {}

    public static File appRoot(Context ctx) {
        return new File(ctx.getFilesDir(), "pocketx86");
    }

    public static File rootfsDir(Context ctx) {
        return new File(appRoot(ctx), "runtime/rootfs");
    }

    public static File resolveInstalled(File rootfs) {
        if (rootfs == null) return null;
        for (String rel : ROOTFS_REL) {
            File f = new File(rootfs, rel);
            if (isUsable(f)) return f;
        }
        return null;
    }

    public static boolean isInstalled(Context ctx) {
        return resolveInstalled(rootfsDir(ctx)) != null;
    }

    public static File install(Context ctx) throws IOException {
        File rootfs = rootfsDir(ctx);
        File already = resolveInstalled(rootfs);
        if (already != null) {
            Log.i(TAG, "Box64 já no rootfs: " + already.getAbsolutePath());
            return already;
        }

        File src = findSource(ctx);
        if (src == null) src = extractAsset(ctx);
        if (src == null || !src.isFile()) {
            Log.e(TAG, "ERRO: executável Box64 não localizado em third_party/assets");
            return null;
        }
        return copyIntoRootfs(src, rootfs);
    }

    public static File findSource(Context ctx) {
        File files = ctx.getFilesDir();
        File[] roots = {
                files,
                appRoot(ctx),
                new File(files, "PocketX86"),
                ctx.getExternalFilesDir(null)
        };
        for (File root : roots) {
            if (root == null) continue;
            File hit = findUnder(root);
            if (hit != null) return hit;
        }
        return null;
    }

    private static File findUnder(File dir) {
        if (dir == null || !dir.isDirectory()) return null;
        for (String rel : THIRD_PARTY_REL) {
            File f = new File(dir, rel);
            if (isUsable(f)) return f;
        }
        return null;
    }

    private static File extractAsset(Context ctx) throws IOException {
        AssetManager am = ctx.getAssets();
        String[] names = { ASSET_BIN, "third_party/box64", "box64" };
        for (String name : names) {
            try (InputStream in = am.open(name)) {
                File outDir = new File(appRoot(ctx), "third_party");
                if (!outDir.exists() && !outDir.mkdirs()) {
                    throw new IOException("mkdirs falhou: " + outDir);
                }
                File out = new File(outDir, "box64");
                copyStream(in, out);
                out.setExecutable(true, false);
                if (isUsable(out)) return out;
            } catch (IOException ignored) {
            }
        }
        return null;
    }

    private static File copyIntoRootfs(File src, File rootfs) throws IOException {
        File primary = null;
        for (String rel : ROOTFS_REL) {
            File dest = new File(rootfs, rel);
            File parent = dest.getParentFile();
            if (parent != null && !parent.exists() && !parent.mkdirs()) {
                throw new IOException("mkdirs falhou: " + parent);
            }
            copyFile(src, dest);
            dest.setExecutable(true, false);
            if (!isUsable(dest)) throw new IOException("cópia inválida: " + dest);
            if (primary == null) primary = dest;
        }
        return primary;
    }

    private static boolean isUsable(File f) {
        return f != null && f.isFile() && f.canRead() && f.length() > 1024;
    }

    private static void copyFile(File src, File dest) throws IOException {
        if (src.getCanonicalFile().equals(dest.getCanonicalFile())) return;
        try (InputStream in = new FileInputStream(src)) {
            copyStream(in, dest);
        }
    }

    private static void copyStream(InputStream in, File dest) throws IOException {
        File tmp = new File(dest.getParentFile(), dest.getName() + ".tmp");
        try (OutputStream out = new FileOutputStream(tmp)) {
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) >= 0) out.write(buf, 0, n);
            out.flush();
        }
        if (dest.exists() && !dest.delete()) {
            Log.w(TAG, "não removeu " + dest);
        }
        if (!tmp.renameTo(dest)) {
            try (InputStream in2 = new FileInputStream(tmp);
                 OutputStream out2 = new FileOutputStream(dest)) {
                byte[] buf = new byte[64 * 1024];
                int n;
                while ((n = in2.read(buf)) >= 0) out2.write(buf, 0, n);
            }
            tmp.delete();
        }
    }
}
