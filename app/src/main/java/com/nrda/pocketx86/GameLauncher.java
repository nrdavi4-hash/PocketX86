package com.nrda.pocketx86;

import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.provider.OpenableColumns;
import android.util.Log;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Helper (NÃO é Activity). Uso: new GameLauncher(this)
 */
public class GameLauncher {

    public static final String TAG = "PocketX86";
    public static final String ERR_BOX64_MISSING = "ERRO: executável Box64 não localizado";

    public interface Callback {
        void onStatus(String message);
        void onLog(String line);
        void onBox64Installed(boolean ok);
        void onProcessFinished(int exitCode);
    }

    private final Context ctx;
    private Callback callback;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final AtomicBoolean running = new AtomicBoolean(false);

    private File exeFile;
    private Process gameProcess;

    public GameLauncher(Context context) {
        this(context, null);
    }

    public GameLauncher(Context context, Callback callback) {
        this.ctx = context.getApplicationContext();
        this.callback = callback;
    }

    public void setCallback(Callback callback) {
        this.callback = callback;
    }

    public void shutdown() {
        stopGame();
        io.shutdownNow();
    }

    public File pocketDir() {
        return new File(ctx.getFilesDir(), "pocketx86");
    }

    public File rootfsDir() {
        return new File(pocketDir(), "runtime/rootfs");
    }

    public File scriptsDir() {
        return new File(pocketDir(), "scripts");
    }

    public File gamesDir() {
        File d = new File(pocketDir(), "games");
        if (!d.exists()) {
            d.mkdirs();
        }
        return d;
    }

    public File findBox64OnDisk() {
        File rootfs = rootfsDir();
        File[] candidates = {
                new File(rootfs, "usr/local/bin/box64"),
                new File(rootfs, "usr/bin/box64")
        };
        for (File f : candidates) {
            if (isUsable(f)) {
                return f;
            }
        }
        return null;
    }

    public boolean isBox64Installed() {
        return findBox64OnDisk() != null;
    }

    public boolean isRunning() {
        return running.get();
    }

    public File getExeFile() {
        return exeFile;
    }

    public void setExeFile(File exeFile) {
        this.exeFile = exeFile;
    }

    public void refreshBox64State() {
        File box = findBox64OnDisk();
        boolean ok = box != null;
        if (ok) {
            log("Box64 OK " + box.getAbsolutePath() + " (" + box.length() + " bytes)");
            status("Box64 pronto.");
        } else {
            log(ERR_BOX64_MISSING);
            status("Falha ao instalar Box64.");
        }
        notifyBox(ok);
    }

    public void installBox64Async() {
        io.execute(this::installBox64);
    }

    public void installBox64() {
        status("Instalando Box64…");
        log("[Box64] tentando third_party / assets…");

        File copied = installFromThirdParty();
        if (isUsable(copied)) {
            log("[Box64] Box64 OK (third_party) " + copied.getAbsolutePath());
            status("Box64 pronto.");
            notifyBox(true);
            return;
        }

        File script = new File(scriptsDir(), "install-box64.sh");
        if (!script.isFile()) {
            log("[Box64] script ausente: " + script.getAbsolutePath());
            log(ERR_BOX64_MISSING);
            status("Falha ao instalar Box64.");
            notifyBox(false);
            return;
        }

        log("[Box64] rodando install-box64.sh no PRoot…");
        int code = runInRootfs(new String[]{"/bin/sh", "/scripts/install-box64.sh"}, false);
        File box = findBox64OnDisk();
        if (box != null) {
            log("[Box64] Box64 OK " + box.getAbsolutePath());
            status("Box64 pronto.");
            notifyBox(true);
        } else {
            log("Falha na instalação. Código: " + code);
            log(ERR_BOX64_MISSING);
            status("Falha ao instalar Box64.");
            notifyBox(false);
        }
    }

    public void importExe(Uri uri) {
        if (uri == null) {
            return;
        }
        String name = "game.exe";
        try (android.database.Cursor c = ctx.getContentResolver().query(
                uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                String n = c.getString(0);
                if (n != null && n.toLowerCase().endsWith(".exe")) {
                    name = n;
                }
            }
        } catch (Exception ignored) {
        }

        File dest = new File(gamesDir(), name.replaceAll("[^A-Za-z0-9._-]", "_"));
        try (InputStream in = ctx.getContentResolver().openInputStream(uri);
             OutputStream out = new FileOutputStream(dest)) {
            if (in == null) {
                throw new java.io.IOException("não abriu " + uri);
            }
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) >= 0) {
                out.write(buf, 0, n);
            }
        } catch (Exception e) {
            log("Falha ao copiar EXE: " + e.getMessage());
            return;
        }
        exeFile = dest;
        log("EXE: " + dest.getAbsolutePath());
        refreshBox64State();
    }

    public void startGameAsync() {
        io.execute(this::startGame);
    }

    public void startGame() {
        if (!running.compareAndSet(false, true)) {
            return;
        }

        File box = findBox64OnDisk();
        if (box == null) {
            running.set(false);
            log(ERR_BOX64_MISSING);
            status("Falha ao instalar Box64.");
            notifyBox(false);
            notifyDone(127);
            return;
        }
        if (exeFile == null || !exeFile.isFile()) {
            running.set(false);
            log("ERRO: nenhum .exe selecionado");
            notifyDone(127);
            return;
        }
        File script = new File(scriptsDir(), "run-exe.sh");
        if (!script.isFile()) {
            running.set(false);
            log("ERRO: script não encontrado: " + script.getAbsolutePath());
            notifyDone(127);
            return;
        }

        status("Iniciando…");
        log("Iniciando " + exeFile.getName());
        int code = runInRootfs(new String[]{
                "/bin/sh", "/pocketx86/scripts/run-exe.sh", "/game.exe"
        }, true);
        running.set(false);
        log("Processo encerrado. Código: " + code);
        status(code == 0 ? "Encerrado." : "Falhou (código " + code + ").");
        notifyDone(code);
    }

    public void stopGame() {
        Process p = gameProcess;
        if (p != null) {
            p.destroy();
            if (Build.VERSION.SDK_INT >= 26) {
                try {
                    if (p.isAlive()) {
                        p.destroyForcibly();
                    }
                } catch (Exception ignored) {
                }
            }
        }
        running.set(false);
        log("PARAR PROCESSADO");
    }

    private File installFromThirdParty() {
        File rootfs = rootfsDir();
        File already = findBox64OnDisk();
        if (already != null) {
            return already;
        }

        File src = findThirdPartyBinary();
        if (src == null) {
            src = extractAssetBox64();
        }
        if (!isUsable(src)) {
            return null;
        }

        String[] rels = {"usr/local/bin/box64", "usr/bin/box64"};
        File primary = null;
        try {
            for (String rel : rels) {
                File dest = new File(rootfs, rel);
                File parent = dest.getParentFile();
                if (parent != null && !parent.exists() && !parent.mkdirs()) {
                    log("[Box64] mkdirs falhou: " + parent);
                    return null;
                }
                copyFile(src, dest);
                dest.setExecutable(true, false);
                if (!isUsable(dest)) {
                    return null;
                }
                if (primary == null) {
                    primary = dest;
                }
            }
        } catch (Exception e) {
            log("[Box64] cópia third_party: " + e.getMessage());
            return null;
        }
        return primary;
    }

    private File findThirdPartyBinary() {
        File files = ctx.getFilesDir();
        File[] roots = {
                files,
                pocketDir(),
                new File(files, "PocketX86"),
                ctx.getExternalFilesDir(null)
        };
        String[] rels = {
                "third_party/box64",
                "third_party/box64/box64",
                "third_party/box64/build/box64",
                "pocketx86/third_party/box64",
                "pocketx86/third_party/box64/box64"
        };
        for (File root : roots) {
            if (root == null) {
                continue;
            }
            for (String rel : rels) {
                File f = new File(root, rel);
                if (isUsable(f)) {
                    return f;
                }
            }
        }
        return null;
    }

    private File extractAssetBox64() {
        String[] names = {
                "pocketx86/third_party/box64",
                "third_party/box64",
                "box64"
        };
        File outDir = new File(pocketDir(), "third_party");
        File out = new File(outDir, "box64");
        for (String name : names) {
            try (InputStream in = ctx.getAssets().open(name)) {
                if (!outDir.exists() && !outDir.mkdirs()) {
                    return null;
                }
                copyStream(in, out);
                out.setExecutable(true, false);
                if (isUsable(out)) {
                    return out;
                }
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    private int runInRootfs(String[] argvInside, boolean bindGame) {
        File proot = new File(ctx.getApplicationInfo().nativeLibraryDir, "libproot.so");
        File rootfs = rootfsDir();
        if (!proot.isFile()) {
            log("ERRO: libproot.so não encontrado em " + proot.getAbsolutePath());
            return 127;
        }
        if (!rootfs.isDirectory()) {
            log("ERRO: rootfs ausente: " + rootfs.getAbsolutePath());
            return 127;
        }

        List<String> cmd = new ArrayList<>();
        cmd.add(proot.getAbsolutePath());
        cmd.add("--kill-on-exit");
        cmd.add("-S");
        cmd.add(rootfs.getAbsolutePath());
        cmd.add("-w");
        cmd.add("/");
        cmd.add("-b");
        cmd.add("/dev");
        cmd.add("-b");
        cmd.add("/proc");
        cmd.add("-b");
        cmd.add("/sys");
        if (scriptsDir().isDirectory()) {
            cmd.add("-b");
            cmd.add(scriptsDir().getAbsolutePath() + ":/scripts");
            cmd.add("-b");
            cmd.add(pocketDir().getAbsolutePath() + ":/pocketx86");
        }
        if (gamesDir().isDirectory()) {
            cmd.add("-b");
            cmd.add(gamesDir().getAbsolutePath() + ":/games");
        }
        if (bindGame && exeFile != null && exeFile.isFile()) {
            cmd.add("-b");
            cmd.add(exeFile.getAbsolutePath() + ":/game.exe");
        }
        cmd.add("--");
        for (String a : argvInside) {
            cmd.add(a);
        }

        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.redirectErrorStream(true);
        pb.environment().put("PROOT_TMP_DIR", ctx.getCacheDir().getAbsolutePath());
        pb.environment().put(
                "PROOT_LOADER",
                new File(ctx.getApplicationInfo().nativeLibraryDir, "libprootloader.so").getAbsolutePath());
        File loader32 = new File(ctx.getApplicationInfo().nativeLibraryDir, "libprootloader32.so");
        if (loader32.isFile()) {
            pb.environment().put("PROOT_LOADER_32", loader32.getAbsolutePath());
        }
        pb.environment().put("BOX64_LOG", "1");
        pb.environment().put("LANG", "C.UTF-8");
        pb.environment().put("HOME", "/root");
        pb.environment().put("PATH", "/usr/local/bin:/usr/bin:/bin");

        log("$ " + join(cmd));
        try {
            Process p = pb.start();
            gameProcess = p;
            try (BufferedReader br = new BufferedReader(
                    new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) {
                    log("[Box64] " + line);
                }
            }
            int code = p.waitFor();
            gameProcess = null;
            return code;
        } catch (Exception e) {
            log("PRoot: " + e.getMessage());
            Log.e(TAG, "proot", e);
            gameProcess = null;
            return 1;
        }
    }

    private static boolean isUsable(File f) {
        return f != null && f.isFile() && f.canRead() && f.length() > 1024;
    }

    private static void copyFile(File src, File dest) throws java.io.IOException {
        if (src.getCanonicalFile().equals(dest.getCanonicalFile())) {
            return;
        }
        try (InputStream in = new FileInputStream(src)) {
            copyStream(in, dest);
        }
    }

    private static void copyStream(InputStream in, File dest) throws java.io.IOException {
        File parent = dest.getParentFile();
        File tmp = new File(parent, dest.getName() + ".tmp");
        try (OutputStream out = new FileOutputStream(tmp)) {
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) >= 0) {
                out.write(buf, 0, n);
            }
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
                while ((n = in2.read(buf)) >= 0) {
                    out2.write(buf, 0, n);
                }
            }
            tmp.delete();
        }
    }

    private static String join(List<String> cmd) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < cmd.size(); i++) {
            if (i > 0) {
                sb.append(' ');
            }
            sb.append(cmd.get(i));
        }
        return sb.toString();
    }

    private void log(String line) {
        Log.i(TAG, line);
        if (callback != null) {
            callback.onLog(line);
        }
    }

    private void status(String msg) {
        if (callback != null) {
            callback.onStatus(msg);
        }
    }

    private void notifyBox(boolean ok) {
        if (callback != null) {
            callback.onBox64Installed(ok);
        }
    }

    private void notifyDone(int code) {
        if (callback != null) {
            callback.onProcessFinished(code);
        }
    }
}
