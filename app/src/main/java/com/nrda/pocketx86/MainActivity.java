package com.nrda.pocketx86;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/**
 * Tela principal estilo Game Hub:
 * - Biblioteca de jogos
 * - Status do runtime
 * - Adicionar EXE
 * - Lançar com configurações
 */
public class MainActivity extends Activity {

    private static final int PICK_EXE = 1001;

    private GameManager gameManager;
    private SettingsManager settingsManager;
    private TextView statusText;
    private TextView runtimeStatus;
    private LinearLayout gameList;
    private TextView logView;
    private Button playButton;
    private Game selectedGame;

    static {
        try {
            System.loadLibrary("pocketx86");
        } catch (UnsatisfiedLinkError ignored) {
            // native opcional nesta fase
        }
    }

    private native String nativeValidateExe(byte[] data);

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);

        gameManager = new GameManager(this);
        settingsManager = new SettingsManager(this);

        buildUi();

        try {
            RuntimeInstaller.installScripts(this);
            appendLog("Scripts preparados.");
        } catch (Exception e) {
            appendLog("Erro nos scripts: " + e.getMessage());
        }

        refreshGameList();
        checkRuntimeStatus();
        appendLog("PocketX86 iniciado em " + android.os.Build.MODEL);
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(20, 24, 20, 16);
        root.setBackgroundColor(0xFF0D1117);

        // Título
        TextView title = new TextView(this);
        title.setText("PocketX86");
        title.setTextSize(26);
        title.setTextColor(0xFFFFFFFF);
        title.setPadding(0, 0, 0, 4);
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("PC Games on Android · estilo Game Hub");
        subtitle.setTextColor(0xFF8B949E);
        subtitle.setTextSize(13);
        subtitle.setPadding(0, 0, 0, 16);
        root.addView(subtitle);

        // Status do runtime
        runtimeStatus = new TextView(this);
        runtimeStatus.setTextColor(0xFFF0883E);
        runtimeStatus.setTextSize(12);
        runtimeStatus.setPadding(0, 0, 0, 12);
        root.addView(runtimeStatus);

        // Botões de ação
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);

        Button addBtn = makeButton("＋ Adicionar EXE", 0xFF238636);
        addBtn.setOnClickListener(v -> pickExe());
        actions.addView(addBtn, new LinearLayout.LayoutParams(0, -2, 1));

        playButton = makeButton("▶ JOGAR", 0xFF1F6FEB);
        playButton.setEnabled(false);
        playButton.setOnClickListener(v -> launchSelected());
        actions.addView(playButton, new LinearLayout.LayoutParams(0, -2, 1));

        root.addView(actions);

        // Status do jogo selecionado
        statusText = new TextView(this);
        statusText.setText("Nenhum jogo selecionado");
        statusText.setTextColor(0xFFB8C7D1);
        statusText.setPadding(0, 14, 0, 8);
        root.addView(statusText);

        // Lista de jogos
        TextView libTitle = new TextView(this);
        libTitle.setText("BIBLIOTECA");
        libTitle.setTextColor(0xFF63D5C7);
        libTitle.setTextSize(12);
        libTitle.setPadding(0, 8, 0, 6);
        root.addView(libTitle);

        gameList = new LinearLayout(this);
        gameList.setOrientation(LinearLayout.VERTICAL);

        ScrollView gameScroll = new ScrollView(this);
        gameScroll.addView(gameList);
        root.addView(gameScroll, new LinearLayout.LayoutParams(-1, 0, 1.2f));

        // Log
        TextView logTitle = new TextView(this);
        logTitle.setText("LOG");
        logTitle.setTextColor(0xFF63D5C7);
        logTitle.setTextSize(12);
        logTitle.setPadding(0, 12, 0, 4);
        root.addView(logTitle);

        logView = new TextView(this);
        logView.setTextColor(0xFFE4EDF2);
        logView.setTextSize(11);
        logView.setTextIsSelectable(true);

        ScrollView logScroll = new ScrollView(this);
        logScroll.addView(logView);
        root.addView(logScroll, new LinearLayout.LayoutParams(-1, 0, 0.8f));

        setContentView(root);
    }

    private Button makeButton(String text, int color) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(0xFFFFFFFF);
        b.setBackgroundColor(color);
        b.setAllCaps(false);
        return b;
    }

    private void refreshGameList() {
        gameList.removeAllViews();
        List<Game> games = gameManager.getGames();

        if (games.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("Nenhum jogo ainda.\nToque em “Adicionar EXE”.");
            empty.setTextColor(0xFF8B949E);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, 24, 0, 24);
            gameList.addView(empty);
            return;
        }

        for (final Game g : games) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(12, 10, 12, 10);
            row.setBackgroundColor(
                    selectedGame != null && selectedGame.id.equals(g.id)
                            ? 0xFF1F2A3A : 0xFF161B22);

            TextView name = new TextView(this);
            name.setText(g.getDisplayName());
            name.setTextColor(0xFFFFFFFF);
            name.setTextSize(15);
            row.addView(name);

            TextView meta = new TextView(this);
            meta.setText(g.box64Preset.label + " · " + g.graphicsBackend.label
                    + " · " + g.prefixName);
            meta.setTextColor(0xFF8B949E);
            meta.setTextSize(11);
            row.addView(meta);

            row.setOnClickListener(v -> {
                selectedGame = g;
                statusText.setText("Selecionado: " + g.getDisplayName());
                playButton.setEnabled(true);
                refreshGameList();
            });

            row.setOnLongClickListener(v -> {
                showGameOptions(g);
                return true;
            });

            gameList.addView(row, new LinearLayout.LayoutParams(-1, -2));
            // espaçamento
            View spacer = new View(this);
            spacer.setMinimumHeight(6);
            gameList.addView(spacer);
        }
    }

    private void showGameOptions(final Game g) {
        String[] options = {
                "Jogar",
                "Preset Performance",
                "Preset Stability",
                "Preset Compatibility",
                "Usar DXVK",
                "Usar WineD3D",
                "Remover da biblioteca"
        };

        new AlertDialog.Builder(this)
                .setTitle(g.getDisplayName())
                .setItems(options, (d, which) -> {
                    switch (which) {
                        case 0:
                            selectedGame = g;
                            launchSelected();
                            break;
                        case 1:
                            g.box64Preset = Game.Box64Preset.PERFORMANCE;
                            gameManager.update(g);
                            refreshGameList();
                            break;
                        case 2:
                            g.box64Preset = Game.Box64Preset.STABILITY;
                            gameManager.update(g);
                            refreshGameList();
                            break;
                        case 3:
                            g.box64Preset = Game.Box64Preset.COMPATIBILITY;
                            gameManager.update(g);
                            refreshGameList();
                            break;
                        case 4:
                            g.graphicsBackend = Game.GraphicsBackend.DXVK;
                            gameManager.update(g);
                            refreshGameList();
                            break;
                        case 5:
                            g.graphicsBackend = Game.GraphicsBackend.WINE_D3D;
                            gameManager.update(g);
                            refreshGameList();
                            break;
                        case 6:
                            gameManager.remove(g.id);
                            if (selectedGame != null && selectedGame.id.equals(g.id)) {
                                selectedGame = null;
                                playButton.setEnabled(false);
                                statusText.setText("Nenhum jogo selecionado");
                            }
                            refreshGameList();
                            break;
                    }
                })
                .show();
    }

    private void pickExe() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.setType("*/*");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(intent, PICK_EXE);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != PICK_EXE || resultCode != RESULT_OK || data == null) return;

        Uri uri = data.getData();
        if (uri == null) return;

        try {
            String name = getFileName(uri);
            if (!name.toLowerCase().endsWith(".exe")) {
                throw new IOException("Selecione um arquivo .exe");
            }

            File gamesDir = new File(getFilesDir(), "pocketx86/games");
            if (!gamesDir.exists() && !gamesDir.mkdirs()) {
                throw new IOException("Não foi possível criar pasta de jogos");
            }

            File dest = new File(gamesDir, name);
            ByteArrayOutputStream header = new ByteArrayOutputStream();

            try (InputStream in = getContentResolver().openInputStream(uri);
                 FileOutputStream out = new FileOutputStream(dest)) {

                if (in == null) throw new IOException("Não foi possível abrir o arquivo");

                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) != -1) {
                    out.write(buf, 0, n);
                    if (header.size() < 65536) {
                        header.write(buf, 0, Math.min(n, 65536 - header.size()));
                    }
                }
            }

            // Validação nativa opcional
            try {
                String validation = nativeValidateExe(header.toByteArray());
                if (validation != null && validation.startsWith("ERRO:")) {
                    dest.delete();
                    throw new IOException(validation);
                }
                if (validation != null) appendLog(validation);
            } catch (UnsatisfiedLinkError ignored) {
                appendLog("Validação nativa indisponível (ok nesta fase).");
            }

            Game game = new Game(name.replace(".exe", "").replace(".EXE", ""), dest.getAbsolutePath());
            gameManager.add(game);
            selectedGame = game;
            statusText.setText("Selecionado: " + game.getDisplayName());
            playButton.setEnabled(true);
            refreshGameList();
            appendLog("Jogo adicionado: " + game.getDisplayName());

        } catch (Exception e) {
            appendLog("Erro: " + e.getMessage());
            Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void launchSelected() {
        if (selectedGame == null || !selectedGame.isValid()) {
            appendLog("Selecione um jogo válido primeiro.");
            return;
        }

        playButton.setEnabled(false);
        statusText.setText("Iniciando: " + selectedGame.getDisplayName());
        gameManager.markPlayed(selectedGame.id);

        final Game game = selectedGame;

        new Thread(() -> {
            try {
                Process process = new GameLauncher().launch(this, game);

                try (java.io.BufferedReader reader = new java.io.BufferedReader(
                        new java.io.InputStreamReader(process.getInputStream()))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        final String msg = line;
                        runOnUiThread(() -> appendLog(msg));
                    }
                }

                int code = process.waitFor();
                runOnUiThread(() -> {
                    appendLog("Processo encerrado (código " + code + ")");
                    statusText.setText("Jogo encerrado");
                    playButton.setEnabled(true);
                    refreshGameList();
                });

            } catch (Exception e) {
                runOnUiThread(() -> {
                    appendLog("Falha: " + e.getMessage());
                    statusText.setText("Falha ao iniciar");
                    playButton.setEnabled(true);
                });
            }
        }).start();
    }

    private void checkRuntimeStatus() {
        File home = new File(getFilesDir(), "pocketx86");
        File rootfsA = new File(home, "runtime/rootfs/usr/bin/env");
        File rootfsB = new File(home, "rootfs/usr/bin/env");
        File prootA = new File(home, "runtime/bin/proot");
        File prootB = new File(home, "bin/proot");

        boolean hasRootfs = rootfsA.isFile() || rootfsB.isFile();
        boolean hasProot = prootA.canExecute() || prootB.canExecute();

        if (hasRootfs && hasProot) {
            runtimeStatus.setText("● Runtime detectado — pronto para tentar rodar jogos");
            runtimeStatus.setTextColor(0xFF3FB950);
        } else if (hasRootfs || hasProot) {
            runtimeStatus.setText("◐ Runtime incompleto — falta RootFS ou PRoot");
            runtimeStatus.setTextColor(0xFFF0883E);
        } else {
            runtimeStatus.setText("○ Runtime não instalado — o app só gerencia a biblioteca por enquanto");
            runtimeStatus.setTextColor(0xFFF85149);
        }
    }

    private String getFileName(Uri uri) {
        String name = "game.exe";
        try (Cursor c = getContentResolver().query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) name = c.getString(idx);
            }
        } catch (Exception ignored) {
        }
        return name.replaceAll("[^a-zA-Z0-9._-]", "_");
    }

    private void appendLog(String message) {
        if (logView == null) return;
        String time = new java.text.SimpleDateFormat("HH:mm:ss",
                java.util.Locale.getDefault()).format(new java.util.Date());
        logView.append("[" + time + "] " + message + "\n");
    }
}
