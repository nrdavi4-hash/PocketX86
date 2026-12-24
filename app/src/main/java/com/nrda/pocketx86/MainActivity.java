
package com.nrda.pocketx86;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.graphics.Typeface;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

public class MainActivity extends Activity {

    private static final int REQUEST_EXE = 1001;

    private GameManager gameManager;

    private LinearLayout root;
    private LinearLayout gameList;
    private TextView statusText;
    private TextView selectedText;
    private TextView logText;

    private Button playButton;
    private Button stopButton;

    private Game selectedGame;

    private volatile Process runningProcess;
    private volatile boolean launching = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        gameManager = new GameManager(this);

        try {
            RuntimeInstaller.installScripts(this);
        } catch (Exception e) {
            android.util.Log.e(
                    "PocketX86",
                    "Erro instalando scripts",
                    e
            );
        }

        createInterface();
        refreshGames();

        setStatus("PocketX86 iniciado.");
    }

    private void createInterface() {

        ScrollView scroll = new ScrollView(this);

        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(24, 24, 24, 24);

        scroll.addView(root);
        setContentView(scroll);

        TextView title = new TextView(this);
        title.setText("POCKETX86");
        title.setTextSize(28);
        title.setTypeface(null, Typeface.BOLD);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("Windows EXE Launcher para Android");
        subtitle.setTextSize(14);
        subtitle.setGravity(Gravity.CENTER);
        root.addView(subtitle);

        addSpace();

        statusText = new TextView(this);
        statusText.setTextSize(14);
        statusText.setText("Inicializando...");
        root.addView(statusText);

        addSpace();

        Button addButton = new Button(this);
        addButton.setText("ADICIONAR EXE");
        addButton.setOnClickListener(v -> openExePicker());
        root.addView(addButton);

        addSpace();

        TextView libraryTitle = new TextView(this);
        libraryTitle.setText("Minha biblioteca");
        libraryTitle.setTextSize(20);
        libraryTitle.setTypeface(null, Typeface.BOLD);
        root.addView(libraryTitle);

        gameList = new LinearLayout(this);
        gameList.setOrientation(LinearLayout.VERTICAL);
        root.addView(gameList);

        addSpace();

        selectedText = new TextView(this);
        selectedText.setText("Nenhum jogo selecionado.");
        selectedText.setTextSize(15);
        root.addView(selectedText);

        playButton = new Button(this);
        playButton.setText("JOGAR");
        playButton.setEnabled(false);
        playButton.setOnClickListener(v -> launchSelected());
        root.addView(playButton);

        stopButton = new Button(this);
        stopButton.setText("PARAR JOGO");
        stopButton.setEnabled(false);
        stopButton.setOnClickListener(v -> stopGame());
        root.addView(stopButton);

        Button settingsButton = new Button(this);
        settingsButton.setText("CONFIGURAÇÕES");
        settingsButton.setOnClickListener(v -> openSettings());
        root.addView(settingsButton);

        addSpace();

        TextView logsTitle = new TextView(this);
        logsTitle.setText("Logs");
        logsTitle.setTextSize(20);
        logsTitle.setTypeface(null, Typeface.BOLD);
        root.addView(logsTitle);

        logText = new TextView(this);
        logText.setTextSize(12);
        logText.setTypeface(Typeface.MONOSPACE);
        logText.setText("Aguardando execução...");
        root.addView(logText);
    }

    private void addSpace() {
        View space = new View(this);
        root.addView(
                space,
                new LinearLayout.LayoutParams(
                        1,
                        18
                )
        );
    }

    private void openExePicker() {

        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);

        intent.setType("*/*");
        intent.addCategory(Intent.CATEGORY_OPENABLE);

        try {
            startActivityForResult(intent, REQUEST_EXE);
        } catch (Exception e) {
            appendLog("Não foi possível abrir o seletor: " + e.getMessage());
        }
    }

    @Override
    protected void onActivityResult(
            int requestCode,
            int resultCode,
            Intent data
    ) {
        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode != REQUEST_EXE || resultCode != RESULT_OK) {
            return;
        }

        if (data == null || data.getData() == null) {
            appendLog("Nenhum arquivo selecionado.");
            return;
        }

        Uri uri = data.getData();

        try {
            importExe(uri);
        } catch (Exception e) {
            appendLog("Erro ao importar EXE: " + e.getMessage());
        }
    }

    private void importExe(Uri uri) throws Exception {

        String fileName = getFileName(uri);

        if (fileName == null ||
                !fileName.toLowerCase().endsWith(".exe")) {

            setStatus("Selecione um arquivo .exe.");
            return;
        }

        File home = new File(getFilesDir(), "pocketx86");
        File gamesDir = new File(home, "games");

        if (!gamesDir.exists() && !gamesDir.mkdirs()) {
            throw new Exception("Não foi possível criar a pasta games.");
        }

        String safeName = System.currentTimeMillis()
                + "_" + fileName.replaceAll("[^a-zA-Z0-9._-]", "_");

        File destination = new File(gamesDir, safeName);

        boolean imported = false;

        try (
                InputStream input = getContentResolver()
                        .openInputStream(uri);

                FileOutputStream output =
                        new FileOutputStream(destination)
        ) {

            if (input == null) {
                throw new Exception("Não foi possível abrir o arquivo.");
            }

            byte[] buffer = new byte[8192];
            int count;

            while ((count = input.read(buffer)) != -1) {
                output.write(buffer, 0, count);
            }

            output.flush();

            if (destination.length() < 2) {
                throw new Exception("Arquivo EXE vazio ou inválido.");
            }

            try (FileInputStream check =
                         new FileInputStream(destination)) {

                int first = check.read();
                int second = check.read();

                if (first != 'M' || second != 'Z') {
                    throw new Exception(
                            "O arquivo não possui assinatura EXE MZ."
                    );
                }
            }

            Game game = new Game(
                    fileName,
                    destination.getAbsolutePath()
            );

            boolean added = gameManager.add(game);

            if (!added) {
                throw new Exception(
                        "Não foi possível adicionar o jogo à biblioteca."
                );
            }

            imported = true;

            selectedGame = game;

            refreshGames();

            setStatus("EXE importado: " + fileName);
            appendLog("Arquivo adicionado: " + destination.getAbsolutePath());

        } finally {
            if (!imported && destination.exists()) {
                // Remove somente o arquivo desta importação que falhou.
                // Não apaga arquivos já existentes na biblioteca.
                // O arquivo só é removido se não tiver sido adicionado.
                destination.delete();
            }
        }
    }

    private String getFileName(Uri uri) {

        String path = uri.getLastPathSegment();

        if (path == null || path.trim().isEmpty()) {
            return "game.exe";
        }

        int slash = path.lastIndexOf('/');
        if (slash >= 0) {
            path = path.substring(slash + 1);
        }

        try {
            path = java.net.URLDecoder.decode(
                    path,
                    "UTF-8"
            );
        } catch (Exception ignored) {
        }

        return path;
    }

    private void refreshGames() {

        gameList.removeAllViews();

        List<Game> games = gameManager.getGames();

        if (games.isEmpty()) {

            TextView empty = new TextView(this);
            empty.setText("Biblioteca vazia. Adicione um EXE.");
            empty.setTextSize(14);

            gameList.addView(empty);

            selectedGame = null;
            selectedText.setText("Nenhum jogo selecionado.");
            playButton.setEnabled(false);

            return;
        }

        for (Game game : games) {

            Button item = new Button(this);

            item.setText(game.getDisplayName());

            item.setOnClickListener(v -> selectGame(game));

            gameList.addView(item);
        }

        if (selectedGame != null) {

            Game current = gameManager.findById(selectedGame.id);

            if (current != null) {
                selectedGame = current;
            } else {
                selectedGame = null;
            }
        }

        if (selectedGame == null) {
            selectGame(games.get(0));
        } else {
            updateSelectedDisplay();
        }
    }

    private void selectGame(Game game) {

        selectedGame = game;

        updateSelectedDisplay();

        appendLog("Selecionado: " + game.getDisplayName());
    }

    private void updateSelectedDisplay() {

        if (selectedGame == null) {
            selectedText.setText("Nenhum jogo selecionado.");
            playButton.setEnabled(false);
            return;
        }

        selectedText.setText(
                "Jogo: " + selectedGame.getDisplayName()
                        + "\nEXE: " + selectedGame.exePath
                        + "\nGráficos: " + selectedGame.graphicsBackend
                        + "\nBox64: " + selectedGame.box64Preset
        );

        playButton.setEnabled(
                !launching && selectedGame.isValid()
        );
    }

    private void launchSelected() {

        if (launching) {
            return;
        }

        if (selectedGame == null) {
            setStatus("Selecione um jogo primeiro.");
            return;
        }

        if (!selectedGame.isValid()) {
            setStatus("O arquivo EXE não existe ou não pode ser lido.");
            return;
        }

        Game game = selectedGame;

        launching = true;
        playButton.setEnabled(false);
        stopButton.setEnabled(false);

        setStatus("Iniciando " + game.getDisplayName() + "...");

        appendLog("Preparando runtime...");
        appendLog("Executável: " + game.exePath);

        new Thread(() -> {

            Process process = null;

            try {

                GameLauncher launcher = new GameLauncher(
                        getApplicationContext()
                );

                process = launcher.launch(this, game);

                runningProcess = process;

                runOnUiThread(() -> {
                    stopButton.setEnabled(true);
                    setStatus("Processo iniciado. Aguardando saída...");
                    appendLog("Processo do jogo iniciado.");
                });

                try (
                        BufferedReader reader =
                                new BufferedReader(
                                        new InputStreamReader(
                                                process.getInputStream(),
                                                StandardCharsets.UTF_8
                                        )
                                )
                ) {

                    String line;

                    while ((line = reader.readLine()) != null) {

                        final String output = line;

                        runOnUiThread(() -> appendLog(output));
                    }
                }

                int exitCode = process.waitFor();

                runOnUiThread(() -> {
                    appendLog("Processo finalizado. Código: " + exitCode);
                    setStatus("Jogo finalizado.");
                });

                gameManager.markPlayed(game.id);

            } catch (Exception e) {

                final String error = e.getMessage() == null
                        ? e.toString()
                        : e.getMessage();

                runOnUiThread(() -> {
                    appendLog("ERRO: " + error);
                    setStatus("Falha ao iniciar o jogo.");
                });

            } finally {

                runningProcess = null;
                launching = false;

                runOnUiThread(() -> {
                    stopButton.setEnabled(false);
                    updateSelectedDisplay();
                });
            }

        }, "PocketX86-Launcher").start();
    }

    private void stopGame() {

        Process process = runningProcess;

        if (process == null) {
            setStatus("Nenhum processo em execução.");
            return;
        }

        try {

            process.destroy();

            appendLog("Solicitado encerramento do processo.");
            setStatus("Encerrando jogo...");

        } catch (Exception e) {
            appendLog("Erro ao parar: " + e.getMessage());
        }
    }

    private void openSettings() {

        try {

            Intent intent = new Intent(
                    this,
                    SettingsActivity.class
            );

            startActivity(intent);

        } catch (Exception e) {
            appendLog("Erro ao abrir configurações: " + e.getMessage());
        }
    }

    private void setStatus(String message) {

        runOnUiThread(() -> {
            if (statusText != null) {
                statusText.setText("Status: " + message);
            }
        });
    }

    private void appendLog(String message) {

        runOnUiThread(() -> {

            if (logText == null) {
                return;
            }

            String old = logText.getText().toString();

            logText.setText(old + "\n" + message);
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();

        // Não encerra automaticamente o jogo ao sair da Activity.
        // O processo pode continuar ativo.
    }
}
