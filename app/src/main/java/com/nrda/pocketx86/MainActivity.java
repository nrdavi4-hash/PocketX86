package com.nrda.pocketx86;

import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.net.Uri;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

public class MainActivity extends Activity {
    private static final int PICK_EXE = 1001;
    private TextView status;
    private TextView log;
    private final GameManager gameManager = new GameManager();
    private final SettingsManager settings = new SettingsManager();

    static { System.loadLibrary("pocketx86"); }
    private native String nativeAnalyze(byte[] data);
    private native String nativeSelfTest();

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        buildUi();
        appendLog("PocketX86 iniciado.");
        appendLog("Aviso: esta versão analisa EXE, mas ainda não executa jogos Windows.");
        appendLog("Dispositivo: " + android.os.Build.MODEL);
    }

    private void buildUi() {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(24, 28, 24, 24);
        page.setBackgroundColor(0xFF101820);

        TextView title = new TextView(this);
        title.setText("PocketX86");
        title.setTextSize(28);
        title.setTextColor(0xFFFFFFFF);
        page.addView(title);

        status = new TextView(this);
        status.setText("Protótipo • análise de executáveis");
        status.setTextColor(0xFFB8C7D1);
        status.setPadding(0, 8, 0, 18);
        page.addView(status);

        addButton(page, "Selecionar arquivo EXE", v -> pickExe());
        addButton(page, "Teste do núcleo", v -> appendLog(nativeSelfTest()));
        addButton(page, "Configurações", v -> appendLog(settings.describe()));
        addButton(page, "Biblioteca de jogos", v -> appendLog(gameManager.describe()));

        TextView logTitle = new TextView(this);
        logTitle.setText("LOG");
        logTitle.setTextColor(0xFF63D5C7);
        logTitle.setPadding(0, 22, 0, 8);
        page.addView(logTitle);

        log = new TextView(this);
        log.setTextColor(0xFFE4EDF2);
        log.setTextSize(13);
        log.setTextIsSelectable(true);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(log);
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        setContentView(page);
    }

    private void addButton(LinearLayout parent, String text, android.view.View.OnClickListener listener) {
        Button button = new Button(this);
        button.setText(text);
        button.setOnClickListener(listener);
        parent.addView(button, new LinearLayout.LayoutParams(-1, -2));
    }

    private void pickExe() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.setType("*/*");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(intent, PICK_EXE);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != PICK_EXE || resultCode != RESULT_OK || data == null) return;
        Uri uri = data.getData();
        if (uri == null) return;
        try (InputStream in = getContentResolver().openInputStream(uri);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            if (in == null) throw new IOException("Não foi possível abrir o arquivo.");
            byte[] buffer = new byte[8192];
            int count;
            int limit = 1024 * 1024;
            while ((count = in.read(buffer)) != -1 && out.size() < limit) {
                int allowed = Math.min(count, limit - out.size());
                out.write(buffer, 0, allowed);
            }
            String result = nativeAnalyze(out.toByteArray());
            status.setText("Arquivo analisado");
            appendLog("Resultado: " + result);
        } catch (Exception e) {
            appendLog("Erro ao ler EXE: " + e.getMessage());
        }
    }

    private void appendLog(String message) {
        if (log != null) log.append("• " + message + "\n");
    }
}
