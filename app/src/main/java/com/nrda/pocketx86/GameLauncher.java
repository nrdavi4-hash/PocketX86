package com.pocketx86;

import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.DocumentsContract;
import android.util.Log;
import android.widget.Button;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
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
 * Tela principal do PocketX86.
 *
 * files/pocketx86/
 *   runtime/rootfs/          Debian ARM64
 *   scripts/run-exe.sh
 *   scripts/install-box64.sh
 *   games/<nome>.exe
 *
 * Box64 é procurado no rootfs em:
 *   usr/local/bin/box64
 *   usr/bin/box64
 * e, se faltar, em PocketX86/third_party (via ThirdPartyBox64).
 */
public class GameLauncher extends AppCompatActivity {

    public static final String TAG = "PocketX86";
    public static final String ERR_BOX64_MISSING = "ERRO: executável Box64 não localizado";

    private static final String[] BOX64_REL = {
            "usr/local/bin/box64",
            "usr/bin/box64"
    };

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final AtomicBoolean running = new AtomicBoolean(false);

    private TextView statusView;
    private TextView logView;
    private ScrollView logScroll;
    private Button btnAddExe;
    private Button btnInstallBox64;
    private Button btnStart;
    private Button btnStop;

    private File exeFile;
    private Process gameProcess;

    private ActivityResultLauncher<Intent> pickExe;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_game_launcher);

        statusView = findViewById(R.id.statusText);
        logView = findViewById(R.id.logText);
        logScroll = findViewById(R.id.logScroll);
        btnAddExe = findViewById(R.id.btnAddExe);
        btnInstallBox64 = findViewById(R.id.btnInstallBox64);
        btnStart = findViewById(R.id.btnStart);
        btnStop = findViewById(R.id.btnStop);

        pickExe = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() != RESULT_OK || result.getData() == null) return;
                    Uri uri = result.getData().getData();
                    if (uri == null) return;
                    io.execute(() -> importExe(uri));
                });

        btnAddExe.setOnClickListener(v -> openExePicker());
        btnInstallBox64.setOnClickListener(v -> io.execute(this::installBox64));
        btnStart.setOnClickListener(v -> io.execute(this::startGame));
        btnStop.setOnClickListener(v -> stopGame());

        btnStart.setEnabled(false);
        btnStop.setEnabled(false);

        io.execute(this::refreshBox64State);
    }

    @Override
    protected void onDestroy() {
        stopGame();
        io.shutdownNow();
        super.onDestroy();
    }

    // -------------------------------------------------------------------------
    // Paths
    // -------------------------------------------------------------------------

    public File pocketDir() {
        return new File(getFilesDir(), "pocketx86");
    }

    public File rootfsDir() {
        return new File(pocketDir(), "runtime/rootfs");
    }

    public File scriptsDir() {
        return new File(pocketDir(), "scripts");
    }

    public File gamesDir() {
        File d = new File(pocketDir(), "games");
        if (!d.exists() && !d.mkdirs()) {
            Log.w(TAG, "não criou " + d);
        }
        return d;
    }

    public File runExeScript() {
        return new File(scriptsDir(), "run-exe.sh");
    }

    public File installBox64Script() {
        return new File(scriptsDir(), "install-box64.sh");
    }

    public File prootBinary() {
        return new File(getApplicationInfo().nativeLibraryDir, "libproot.so");
    }

    /** Caminho Android do Box64 dentro do rootfs (o que o Java deve checar). */
    public File findBox64OnDisk() {
        File fromHelper = ThirdPartyBox64.resolveInstalled(rootfsDir());
        if (fromHelper != null) return fromHelper;
        File rootfs = rootfsDir();
        for (String rel : BOX64_REL) {
            File f = new File(rootfs, rel);
            if (isUsableBinary(f)) return f;
        }
        return null;
    }

    private static boolean isUsableBinary(File f) {
        return f != null && f.isFile() && f.canRead() && f.length() > 1024;
    }

    // -------------------------------------------------------------------------
    // UI
    // -------------------------------------------------------------------------

    private void appendLog(String line) {
        Log.i(TAG, line);
        main.post(() -> {
            if (logView.getText().length() > 80_000) {
                CharSequence cur = logView.getText();
                logView.setText(cur.subSequence(cur.length() / 2, cur.length()));
            }
            logView.append(line);
            logView.append("\n");
            logScroll.post(() -> logScroll.fullScroll(ScrollView.FOCUS_DOWN));
        });
    }

    private void setStatus(String msg) {
        main.post(() -> statusView.setText(msg));
    }

    private void setButtons(boolean boxOk, boolean hasExe, boolean isRunning) {
        main.post(() -> {
            btnInstallBox64.setEnabled(!isRunning);
            btnAddExe.setEnabled(!isRunning);
            btnStart.setEnabled(boxOk && hasExe && !isRunning);
            btnStop.setEnabled(isRunning);
        });
    }

    private void refreshBox64State() {
        File box = findBox64OnDisk();
        boolean boxOk = box != null;
        boolean hasExe = exeFile != null && exeFile.isFile();

        if (boxOk) {
            appendLog("[Box64] Box64 OK " + box.getAbsolutePath()
                    + " (" + box.length() + " bytes)");
            setStatus("Box64 pronto.");
        } else {
            appendLog(ERR_BOX64_MISSING);
            setStatus("Falha ao instalar Box64.");
        }
        setButtons(boxOk, hasExe, running.get());
    }

    // -------------------------------------------------------------------------
    // EXE
    // -------------------------------------------------------------------------

    private void openExePicker() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                "application/x-msdownload",
                "application/vnd.microsoft.portable-executable",
                "application/octet-stream",
                "*/*"
        });
        if (Build.VERSION.SDK_INT >= 26) {
            i.putExtra(DocumentsContract.EXTRA_INITIAL_URI, Uri.parse("content://com.android.externalstorage.documents/document/primary:"));
        }
        pickExe.launch(i);
    }

    private void importExe(Uri uri) {
        String name = "game.exe";
        try (android.database.Cursor c = getContentResolver().query(
                uri, new String[]{android.provider.OpenableColumns.DISPLAY_NAME},
                null, null, null)) {
            if (c != null && c.moveToFirst()) {
                String n = c.getString(0);
                if (n != null && n.toLowerCase().endsWith(".exe")) name = n;
            }
        } catch (Exception ignored) {}

        File dest = new File(gamesDir(), name.replaceAll("[^A-Za-z0-9._-]", "_"));
        try (InputStream in = getContentResolver().openInputStream(uri);
             OutputStream out = new FileOutputStream(dest)) {
            if (in == null) throw new IOException("não abriu " + uri);
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) >= 0) out.write(buf, 0, n);
        } catch (IOException e) {
            appendLog("Falha ao copiar EXE: " + e.getMessage());
            return;
        }
        exeFile = dest;
        appendLog("EXE: " + dest.getAbsolutePath());
        refreshBox64State();
    }

    // -------------------------------------------------------------------------
    // Box64
    // -------------------------------------------------------------------------

    private void installBox64() {
        setStatus("Instalando Box64…");
        appendLog("[Box64] tentando third_party / assets…");
        try {
            File copied = ThirdPartyBox64.install(this);
            if (copied != null && isUsableBinary(copied)) {
                appendLog("[Box64] Box64 OK (third_party) " + copied.getAbsolutePath());
                setStatus("Box64 pronto.");
                refreshBox64State();
                return;
            }
        } catch (IOException e) {
            appendLog("[Box64] third_party: " + e.getMessage());
        }

        File script = installBox64Script();
        if (!script.isFile()) {
            appendLog("[Box64] script ausente: " + script.getAbsolutePath());
            appendLog(ERR_BOX64_MISSING);
            setStatus("Falha ao instalar Box64.");
            refreshBox64State();
            return;
        }

        appendLog("[Box64] rodando install-box64.sh no PRoot…");
        int code = runInRootfs(new String[]{"/bin/sh", "/scripts/install-box64.sh"}, true);
        File box = findBox64OnDisk();
        if (code == 0 && box != null) {
            appendLog("[Box64] Box64 OK " + box.getAbsolutePath());
            setStatus("Box64 pronto.");
        } else {
            appendLog("Falha na instalação. Código: " + code);
            if (box == null) appendLog(ERR_BOX64_MISSING);
            setStatus("Falha ao instalar Box64.");
        }
        refreshBox64State();
    }

    // -------------------------------------------------------------------------
    // Jogo
    // -------------------------------------------------------------------------

    private void startGame() {
        if (!running.compareAndSet(false, true)) return;

        File box = findBox64OnDisk();
        if (box == null) {
            running.set(false);
            appendLog(ERR_BOX64_MISSING);
            setStatus("Falha ao instalar Box64.");
            setButtons(false, exeFile != null, false);
            return;
        }
        if (exeFile == null || !exeFile.isFile()) {
            running.set(false);
            appendLog("ERRO: nenhum .exe selecionado");
            refreshBox64State();
            return;
        }
        File script = runExeScript();
        if (!script.isFile()) {
            running.set(false);
            appendLog("ERRO: script não encontrado: " + script.getAbsolutePath());
            refreshBox64State();
            return;
        }

        setButtons(true, true, true);
        setStatus("Iniciando…");
        appendLog("Iniciando " + exeFile.getName());

        // run-exe.sh vive em files/pocketx86/scripts no Android.
        // Bindamos pocketx86 em /pocketx86 e o EXE em /game.exe.
        String[] cmd = {
                "/bin/sh",
                "/pocketx86/scripts/run-exe.sh",
                "/game.exe"
        };
        int code = runInRootfs(cmd, true);
        running.set(false);
        appendLog("Processo encerrado. Código: " + code);
        setStatus(code == 0 ? "Encerrado." : "Falhou (código " + code + ").");
        refreshBox64State();
    }

    private void stopGame() {
        Process p = gameProcess;
        if (p != null) {
            p.destroy();
            if (Build.VERSION.SDK_INT >= 26) {
                try {
                    if (p.isAlive()) p.destroyForcibly();
                } catch (Exception ignored) {}
            }
        }
        running.set(false);
        appendLog("PARAR PROCESSADO");
        setButtons(findBox64OnDisk() != null, exeFile != null, false);
    }

    // -------------------------------------------------------------------------
    // PRoot
    // -------------------------------------------------------------------------

    /**
     * Executa argv DENTRO do rootfs.
     * Binds: /dev /proc /sys, scripts, games, e o EXE em /game.exe.
     */
    private int runInRootfs(String[] argvInside, boolean bindGame) {
        File proot = prootBinary();
        File rootfs = rootfsDir();
        if (!proot.isFile()) {
            appendLog("ERRO: libproot.so não encontrado em " + proot.getAbsolutePath());
            return 127;
        }
        if (!rootfs.isDirectory()) {
            appendLog("ERRO: rootfs ausente: " + rootfs.getAbsolutePath());
            return 127;
        }

        // install-box64.sh no host: files/pocketx86/scripts
        // dentro do chroot: /scripts  e  /pocketx86/scripts
        File scriptsHost = scriptsDir();
        File gamesHost = gamesDir();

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
        cmd.add("-b");
        cmd.add("/dev/ashmem:/dev/shm");
        if (scriptsHost.isDirectory()) {
            cmd.add("-b");
            cmd.add(scriptsHost.getAbsolutePath() + ":/scripts");
            cmd.add("-b");
            cmd.add(pocketDir().getAbsolutePath() + ":/pocketx86");
        }
        if (gamesHost.isDirectory()) {
            cmd.add("-b");
            cmd.add(gamesHost.getAbsolutePath() + ":/games");
        }
        if (bindGame && exeFile != null && exeFile.isFile()) {
            cmd.add("-b");
            cmd.add(exeFile.getAbsolutePath() + ":/game.exe");
        }
        cmd.add("--");
        for (String a : argvInside) cmd.add(a);

        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.redirectErrorStream(true);
        pb.environment().put("PROOT_TMP_DIR", getCacheDir().getAbsolutePath());
        pb.environment().put("PROOT_LOADER",
                new File(getApplicationInfo().nativeLibraryDir, "libprootloader.so").getAbsolutePath());
        // loader 32 pode não existir; PRoot ignora se vazio em alguns builds
        File loader32 = new File(getApplicationInfo().nativeLibraryDir, "libprootloader32.so");
        if (loader32.isFile()) {
            pb.environment().put("PROOT_LOADER_32", loader32.getAbsolutePath());
        }
        pb.environment().put("BOX64_LOG", "1");
        pb.environment().put("BOX64_NOBANNER", "0");
        pb.environment().put("LANG", "C.UTF-8");
        pb.environment().put("HOME", "/root");
        pb.environment().put("PATH", "/usr/local/bin:/usr/bin:/bin");
        pb.environment().put("LD_LIBRARY_PATH", "/usr/local/lib:/usr/lib");

        appendLog("$ " + String.join(" ", cmd));

        try {
            Process p = pb.start();
            gameProcess = p;
            try (BufferedReader br = new BufferedReader(
                    new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) {
                    appendLog("[Box64] " + line);
                }
            }
            int code = p.waitFor();
            gameProcess = null;
            return code;
        } catch (Exception e) {
            appendLog("PRoot: " + e.getMessage());
            Log.e(TAG, "proot", e);
            gameProcess = null;
            return 1;
        }
    }
}
