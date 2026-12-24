package com.nrda.pocketx86;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;

import java.io.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class GameLauncher {

    public interface Callback {
        void onStatus(String message);
        void onLog(String line);
        void onBox64Installed(boolean ok);
        void onProcessFinished(int exitCode);
    }

    private final Context context;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private Callback callback;
    private volatile Process process;
    private volatile File exeFile;

    public GameLauncher(Context context) {
        this.context = context.getApplicationContext();
    }

    public void setCallback(Callback callback) { this.callback = callback; }

    private File box64() {
        return new File(context.getApplicationInfo().nativeLibraryDir, "libbox64.so");
    }

    private File wine() { return new File(context.getFilesDir(), "wine/bin/wine64"); }

    public boolean isBox64Installed() { return box64().isFile(); }
    public File getExeFile() { return exeFile; }
    public boolean isRunning() { return process != null; }

    public void refreshBox64State() {
        boolean ok = isBox64Installed();
        status(ok ? "Box64 pronto. Adicione um .exe" : "Box64 não está no APK");
        if (callback != null) callback.onBox64Installed(ok);
    }

    public void installBox64Async() {
        // O Android moderno não executa binários baixados: o Box64 vem dentro do APK.
        log("Coloque libbox64.so em app/src/main/jniLibs/arm64-v8a/ e recompile.");
        refreshBox64State();
    }

    public void importExe(Uri uri) {
        executor.execute(() -> {
            try {
                String name = "jogo.exe";
                try (Cursor c = context.getContentResolver().query(uri, null, null, null, null)) {
                    if (c != null && c.moveToFirst()) {
                        int i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                        if (i >= 0) name = new File(c.getString(i)).getName();
                    }
                }
                if (!name.toLowerCase().endsWith(".exe")) {
                    status("Escolha um arquivo .exe");
                    return;
                }
                File dir = new File(context.getFilesDir(), "games");
                dir.mkdirs();
                File out = new File(dir, name);
                try (InputStream in = context.getContentResolver().openInputStream(uri);
                     OutputStream os = new FileOutputStream(out)) {
                    byte[] buf = new byte[65536];
                    int n;
                    while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
                }
                exeFile = out;
                status("Jogo: " + name);
                if (callback != null) callback.onBox64Installed(isBox64Installed());
            } catch (Exception e) {
                log("Erro ao importar: " + e.getMessage());
            }
        });
    }

    public void startGameAsync() {
        executor.execute(() -> {
            if (!isBox64Installed() || exeFile == null) return;
            if (!wine().isFile()) {
                status("Falta o Wine");
                log("Wine x86_64 não encontrado em " + wine());
                return;
            }
            int code = -1;
            try {
                ProcessBuilder pb = new ProcessBuilder(box64().getPath(),
                        wine().getPath(), exeFile.getPath());
                pb.directory(exeFile.getParentFile());
                pb.redirectErrorStream(true);
                pb.environment().put("HOME", context.getFilesDir().getPath());
                pb.environment().put("WINEPREFIX", context.getFilesDir() + "/prefix");
                pb.environment().put("BOX64_LOG", "1");
                process = pb.start();
                status("Rodando " + exeFile.getName());
                if (callback != null) callback.onBox64Installed(true);
                try (BufferedReader r = new BufferedReader(
                        new InputStreamReader(process.getInputStream()))) {
                    String line;
                    while ((line = r.readLine()) != null) log(line);
                }
                code = process.waitFor();
            } catch (Exception e) {
                log("Erro: " + e.getMessage());
            } finally {
                process = null;
                status("Encerrado (código " + code + ")");
                if (callback != null) callback.onProcessFinished(code);
            }
        });
    }

    public void stopGame() {
        Process p = process;
        if (p != null) p.destroy();
    }

    public void shutdown() {
        stopGame();
        callback = null;
        executor.shutdownNow();
    }

    private void status(String s) { if (callback != null) callback.onStatus(s); }
    private void log(String s) { if (callback != null) callback.onLog(s); }
}
