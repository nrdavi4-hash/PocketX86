
package com.nrda.pocketx86;

import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.database.Cursor;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.view.View;

import java.io.File;
import java.io.InputStream;
import java.io.FileOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

public class MainActivity extends Activity {
    private static final int PICK_EXE = 1001;

    private TextView status;
    private TextView log;
    private Button playButton;
    private File selectedExe;

    static {
        System.loadLibrary("pocketx86");
    }

    private native String nativeValidateExe(byte[] data);

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        buildUi();

        try {
            RuntimeInstaller.installScripts(this);
            appendLog("Scripts do PocketX86 preparados.");
        } catch (Exception e) {
            appendLog("Erro preparando scripts: " + e.getMessage());
        }

        appendLog("PocketX86 iniciado.");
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
        status.setText("Nenhum jogo selecionado");
        status.setTextColor(0xFFB8C7D1);
        status.setPadding(0, 12, 0, 18);
        page.addView(status);

        addButton(page, "Selecionar jogo EXE", v -> pickExe());

        playButton = addButton(page, "JOGAR", v -> launchGame());
        playButton.setEnabled(false);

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

    private Button addButton(
            LinearLayout parent,
            String text,
            View.OnClickListener listener) {

        Button button = new Button(this);
        button.setText(text);
        button.setOnClickListener(listener);
        parent.addView(button,
                new LinearLayout.LayoutParams(-1, -2));
        return button;
    }

    private void pickExe() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.setType("*/*");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(intent, PICK_EXE);
    }

    @Override
    protected void onActivityResult(
            int requestCode, int resultCode, Intent data) {

        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode != PICK_EXE ||
                resultCode != RESULT_OK ||
                data == null) return;

        Uri uri = data.getData();
        if (uri == null) return;

        try {
            String name = getFileName(uri);

            if (!name.toLowerCase().endsWith(".exe")) {
                throw new IOException("Selecione um arquivo .exe.");
            }

            File games = new File(
                    getFilesDir(), "pocketx86/games");

            if (!games.exists() && !games.mkdirs()) {
                throw new IOException("Não foi possível criar a pasta games.");
            }

            selectedExe = new File(games, name);

            ByteArrayOutputStream header = new ByteArrayOutputStream();

            try (InputStream in = getContentResolver()
                    .openInputStream(uri);
                 FileOutputStream out =
                    new FileOutputStream(selectedExe)) {

                if (in == null) {
                    throw new IOException("Não foi possível abrir o EXE.");
                }

                byte[] buffer = new byte[8192];
                int count;

                while ((count = in.read(buffer)) != -1) {
                    out.write(buffer, 0, count);

                    if (header.size() < 65536) {
                        int allowed = Math.min(
                                count, 65536 - header.size());
                        header.write(buffer, 0, allowed);
                    }
                }
            }

            String validation =
                    nativeValidateExe(header.toByteArray());

            if (validation.startsWith("ERRO:")) {
                selectedExe.delete();
                selectedExe = null;
                throw new IOException(validation);
            }

            status.setText("Selecionado: " + name);
            appendLog(validation);
            appendLog("Jogo copiado para: " +
                    selectedExe.getAbsolutePath());

            playButton.setEnabled(true);

        } catch (Exception e) {
            selectedExe = null;
            playButton.setEnabled(false);
            appendLog("Erro: " + e.getMessage());
        }
    }

    private String getFileName(Uri uri) {
        String name = "game.exe";

        try (Cursor cursor = getContentResolver()
                .query(uri, null, null, null, null)) {

            if (cursor != null &&
                    cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(
                        OpenableColumns.DISPLAY_NAME);

                if (index >= 0) {
                    name = cursor.getString(index);
                }
            }
        } catch (Exception ignored) {
        }

        return name.replaceAll("[^a-zA-Z0-9._-]", "_");
    }

    private void launchGame() {
        if (selectedExe == null || !selectedExe.isFile()) {
            appendLog("Selecione um jogo primeiro.");
            return;
        }

        playButton.setEnabled(false);
        status.setText("Iniciando jogo...");

        new Thread(() -> {
            try {
                Process process = new GameLauncher()
                        .launch(this, selectedExe.getAbsolutePath());

                try (java.io.BufferedReader reader =
                        new java.io.BufferedReader(
                        new java.io.InputStreamReader(
                                process.getInputStream()))) {

                    String line;
                    while ((line = reader.readLine()) != null) {
                        final String message = line;
                        runOnUiThread(() -> appendLog(message));
                    }
                }

                int exitCode = process.waitFor();

                runOnUiThread(() -> {
                    appendLog("Processo encerrado. Código: " + exitCode);
                    status.setText("Jogo encerrado");
                    playButton.setEnabled(true);
                });

            } catch (Exception e) {
                runOnUiThread(() -> {
                    appendLog("Falha ao iniciar: " + e.getMessage());
                    status.setText("Não foi possível iniciar");
                    playButton.setEnabled(true);
                });
            }
        }).start();
    }

    private void appendLog(String message) {
        if (log != null) {
            log.append("• " + message + "\n");
        }
    }
}
