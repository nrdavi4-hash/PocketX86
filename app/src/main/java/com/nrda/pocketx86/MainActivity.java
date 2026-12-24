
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

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.List;
import java.util.Locale;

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
    private volatile boolean launching = false;

    static {
        try {
            System.loadLibrary("pocketx86");
        } catch (UnsatisfiedLinkError ignored) {
            // A biblioteca nativa é opcional nesta fase.
        }
    }

    private native String nativeValidateExe(byte[] data);

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);

        gameManager = new GameManager(this);
        settingsManager = new SettingsManager(this);

        buildUi();

        try {
            RuntimeInstaller.installScripts(this);
            appendLog("Scripts preparados.");
        } catch (Exception e) {
            appendLog("Erro ao preparar scripts: " + errorMessage(e));
        }

        refreshGameList();
        checkRuntimeStatus();

        appendLog("PocketX86 iniciado: " + android.os.Build.MODEL);
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(20, 24, 20, 16);
        root.setBackgroundColor(0xFF0D1117);

        TextView title = new TextView(this);
        title.setText("PocketX86");
        title.setTextSize(26);
        title.setTextColor(0xFFFFFFFF);
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("PC Games on Android");
        subtitle.setTextColor(0xFF8B949E);
        subtitle.setTextSize(13);
        subtitle.setPadding(0, 0, 0, 16);
        root.addView(subtitle);

        runtimeStatus = new TextView(this);
        runtimeStatus.setTextColor(0xFFF0883E);
        runtimeStatus.setTextSize(12);
        runtimeStatus.setPadding(0, 0, 0, 12);
        root.addView(runtimeStatus);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);

        Button addButton = makeButton("＋ EXE", 0xFF238636);
        addButton.setOnClickListener(v -> pickExe());

        actions.addView(
                addButton,
                new LinearLayout.LayoutParams(0, -2, 1)
        );

        playButton = makeButton("▶ JOGAR", 0xFF1F6FEB);
        playButton.setEnabled(false);
        playButton.setOnClickListener(v -> launchSelected());

        actions.addView(
                playButton,
                new LinearLayout.LayoutParams(0, -2, 1)
        );

        Button settingsButton = makeButton("⚙", 0xFF21262D);
        settingsButton.setOnClickListener(v -> {
            try {
                startActivity(
                        new Intent(this, SettingsActivity.class)
                );
            } catch (Exception e) {
                showToast("Não foi possível abrir configurações.");
            }
        });

        actions.addView(
                settingsButton,
                new LinearLayout.LayoutParams(0, -2, 0.45f)
        );

        root.addView(actions);

        statusText = new TextView(this);
        statusText.setText("Nenhum jogo selecionado");
        statusText.setTextColor(0xFFB8C7D1);
        statusText.setPadding(0, 14, 0, 8);
        root.addView(statusText);

        TextView libraryTitle = new TextView(this);
        libraryTitle.setText("BIBLIOTECA");
        libraryTitle.setTextColor(0xFF63D5C7);
        libraryTitle.setTextSize(12);
        libraryTitle.setPadding(0, 8, 0, 6);
        root.addView(libraryTitle);

        gameList = new LinearLayout(this);
        gameList.setOrientation(LinearLayout.VERTICAL);

        ScrollView gameScroll = new ScrollView(this);
        gameScroll.addView(gameList);

        root.addView(
                gameScroll,
                new LinearLayout.LayoutParams(-1, 0, 1.2f)
        );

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

        root.addView(
                logScroll,
                new LinearLayout.LayoutParams(-1, 0, 0.8f)
        );

        setContentView(root);
    }

    private Button makeButton(String text, int color) {
        Button button = new Button(this);
        button.setText(text);
        button.setTextColor(0xFFFFFFFF);
        button.setBackgroundColor(color);
        button.setAllCaps(false);
        return button;
    }

    private void refreshGameList() {
        if (gameList == null) return;

        gameList.removeAllViews();

        List<Game> games = gameManager.getGames();

        if (games == null || games.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText(
                    "Nenhum jogo ainda.\nToque em Adicionar EXE."
            );
            empty.setTextColor(0xFF8B949E);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, 24, 0, 24);
            gameList.addView(empty);
            return;
        }

        for (final Game game : games) {
            if (game == null) continue;

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(12, 10, 12, 10);

            boolean selected = selectedGame != null
                    && selectedGame.id != null
                    && selectedGame.id.equals(game.id);

            row.setBackgroundColor(
                    selected ? 0xFF1F2A3A : 0xFF161B22
            );

            TextView name = new TextView(this);
            name.setText(game.getDisplayName());
            name.setTextColor(0xFFFFFFFF);
            name.setTextSize(15);
            row.addView(name);

            TextView meta = new TextView(this);
            meta.setText(
                    getPresetName(game.box64Preset)
                            + " · "
                            + getGraphicsName(game.graphicsBackend)
                            + " · "
                            + safeText(game.prefixName, "default")
            );
            meta.setTextColor(0xFF8B949E);
            meta.setTextSize(11);
            row.addView(meta);

            row.setOnClickListener(v -> {
                selectedGame = game;
                statusText.setText(
                        "Selecionado: " + game.getDisplayName()
                );
                playButton.setEnabled(
                        !launching && game.isValid()
                );
                refreshGameList();
            });

            row.setOnLongClickListener(v -> {
                showGameOptions(game);
                return true;
            });

            gameList.addView(
                    row,
                    new LinearLayout.LayoutParams(-1, -2)
            );

            View spacer = new View(this);
            spacer.setMinimumHeight(6);
            gameList.addView(spacer);
        }
    }

    private String getPresetName(Game.Box64Preset preset) {
        if (preset == null) return "Performance";

        switch (preset) {
            case PERFORMANCE:
                return "Performance";
            case STABILITY:
                return "Stability";
            case COMPATIBILITY:
                return "Compatibility";
            default:
                return "Performance";
        }
    }

    private String getGraphicsName(Game.GraphicsBackend backend) {
        if (backend == null) return "WineD3D";

        switch (backend) {
            case DXVK:
                return "DXVK";
            case VKD3D:
                return "VKD3D";
            case WINE_D3D:
            default:
                return "WineD3D";
        }
    }

    private String safeText(String value, String fallback) {
        return value == null || value.trim().isEmpty()
                ? fallback : value;
    }

    private void showGameOptions(final Game game) {
        String[] options = {
                "Jogar",
                "Preset Performance",
                "Preset Stability",
                "Preset Compatibility",
                "Usar DXVK",
                "Usar VKD3D",
                "Usar WineD3D",
                "Remover da biblioteca"
        };

        new AlertDialog.Builder(this)
                .setTitle(game.getDisplayName())
                .setItems(options, (dialog, which) -> {
                    switch (which) {
                        case 0:
                            selectedGame = game;
                            updateSelection();
                            launchSelected();
                            break;

                        case 1:
                            game.box64Preset =
                                    Game.Box64Preset.PERFORMANCE;
                            saveGame(game);
                            break;

                        case 2:
                            game.box64Preset =
                                    Game.Box64Preset.STABILITY;
                            saveGame(game);
                            break;

                        case 3:
                            game.box64Preset =
                                    Game.Box64Preset.COMPATIBILITY;
                            saveGame(game);
                            break;

                        case 4:
                            game.graphicsBackend =
                                    Game.GraphicsBackend.DXVK;
                            saveGame(game);
                            break;

                        case 5:
                            game.graphicsBackend =
                                    Game.GraphicsBackend.VKD3D;
                            saveGame(game);
                            break;

                        case 6:
                            game.graphicsBackend =
                                    Game.GraphicsBackend.WINE_D3D;
                            saveGame(game);
                            break;

                        case 7:
                            removeGame(game);
                            break;
                    }
                })
                .show();
    }

    private void saveGame(Game game) {
        try {
            gameManager.update(game);
            appendLog("Configuração atualizada: "
                    + game.getDisplayName());
            refreshGameList();
        } catch (Exception e) {
            appendLog("Erro ao salvar: " + errorMessage(e));
        }
    }

    private void removeGame(Game game) {
        try {
            gameManager.remove(game.id);

            if (selectedGame != null
                    && selectedGame.id != null
                    && selectedGame.id.equals(game.id)) {
                selectedGame = null;
            }

            updateSelection();
            refreshGameList();

            appendLog("Jogo removido da biblioteca.");
        } catch (Exception e) {
            appendLog("Erro ao remover: " + errorMessage(e));
        }
    }

    private void updateSelection() {
        if (selectedGame == null) {
            statusText.setText("Nenhum jogo selecionado");
            playButton.setEnabled(false);
        } else {
            statusText.setText(
                    "Selecionado: " + selectedGame.getDisplayName()
            );
            playButton.setEnabled(
                    !launching && selectedGame.isValid()
            );
        }

        refreshGameList();
    }

    private void pickExe() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.setType("*/*");
        intent.addCategory(Intent.CATEGORY_OPENABLE);

        try {
            startActivityForResult(intent, PICK_EXE);
        } catch (Exception e) {
            showToast("Não foi possível abrir o seletor de arquivos.");
        }
    }

    @Override
    protected void onActivityResult(
            int requestCode,
            int resultCode,
            Intent data
    ) {
        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode != PICK_EXE
                || resultCode != RESULT_OK
                || data == null) {
            return;
        }

        Uri uri = data.getData();

        if (uri == null) {
            showToast("Arquivo inválido.");
            return;
        }

        File destination = null;

        try {
            String name = getFileName(uri);

            if (!name.toLowerCase(Locale.ROOT).endsWith(".exe")) {
                throw new IOException("Selecione um arquivo .exe.");
            }

            File gamesDir = new File(
                    getFilesDir(),
                    "pocketx86/games"
            );

            if (!gamesDir.exists() && !gamesDir.mkdirs()) {
                throw new IOException(
                        "Não foi possível criar a pasta de jogos."
                );
            }

            destination = createUniqueGameFile(gamesDir, name);

            try (InputStream input =
                         getContentResolver().openInputStream(uri);
                 FileOutputStream output =
                         new FileOutputStream(destination)) {

                if (input == null) {
                    throw new IOException(
                            "Não foi possível abrir o arquivo."
                    );
                }

                byte[] buffer = new byte[8192];
                int length;

                while ((length = input.read(buffer)) != -1) {
                    output.write(buffer, 0, length);
                }

                output.flush();
            }

            if (!destination.exists() || destination.length() == 0) {
                throw new IOException("O arquivo EXE está vazio.");
            }

            validateExe(destination);

            String displayName = name.substring(
                    0, name.length() - 4
            );

            Game game = new Game(
                    displayName,
                    destination.getAbsolutePath()
            );

            gameManager.add(game);

            selectedGame = game;
            updateSelection();

            appendLog("Jogo adicionado: " + displayName);

        } catch (Exception e) {
            if (destination != null && destination.exists()) {
                // Só remove o arquivo se a inclusão falhou.
                destination.delete();
            }

            String message = errorMessage(e);
            appendLog("Erro ao adicionar EXE: " + message);
            showToast(message);
        }
    }

    private void validateExe(File file) throws IOException {
        byte[] header = new byte[65536];
        int count = 0;

        try (InputStream input =
                     new java.io.FileInputStream(file)) {

            while (count < header.length) {
                int read = input.read(
                        header,
                        count,
                        header.length - count
                );

                if (read == -1) break;
                count += read;
            }
        }

        if (count < 2
                || header[0] != 'M'
                || header[1] != 'Z') {
            throw new IOException(
                    "O arquivo selecionado não possui cabeçalho EXE válido."
            );
        }

        try {
            String result = nativeValidateExe(
                    java.util.Arrays.copyOf(header, count)
            );

            if (result != null) {
                appendLog("Validação: " + result);

                if (result.startsWith("ERRO:")) {
                    throw new IOException(result);
                }
            }
        } catch (UnsatisfiedLinkError ignored) {
            appendLog("Validação nativa indisponível.");
        }
    }

    private File createUniqueGameFile(
            File directory,
            String name
    ) {
        File file = new File(directory, name);

        if (!file.exists()) return file;

        int dot = name.lastIndexOf('.');
        String base = dot > 0
                ? name.substring(0, dot) : name;
        String extension = dot > 0
                ? name.substring(dot) : "";

        int number = 2;

        do {
            file = new File(
                    directory,
                    base + "_" + number + extension
            );
            number++;
        } while (file.exists());

        return file;
    }

    private void launchSelected() {
        if (launching) return;

        if (selectedGame == null || !selectedGame.isValid()) {
            appendLog("Selecione um jogo válido primeiro.");
            showToast("Selecione um EXE válido.");
            return;
        }

        final Game game = selectedGame;

        launching = true;
        playButton.setEnabled(false);
        statusText.setText("Iniciando: " + game.getDisplayName());

        gameManager.markPlayed(game.id);

        appendLog("Iniciando: " + game.getDisplayName());

        Thread launchThread = new Thread(() -> {
            Process process = null;

            try {
                process = new GameLauncher().launch(this, game);

                if (process == null) {
                    throw new IOException(
                            "O lançador não retornou um processo."
                    );
                }

                final Process runningProcess = process;

                Thread errorReader = new Thread(() -> {
                    readProcessStream(
                            runningProcess.getErrorStream(),
                            "[ERRO] "
                    );
                });

                errorReader.start();

                try (BufferedReader reader =
                             new BufferedReader(
                                     new InputStreamReader(
                                             runningProcess.getInputStream()
                                     )
                             )) {

                    String line;

                    while ((line = reader.readLine()) != null) {
                        final String message = line;
                        runOnUiThread(
                                () -> appendLog(message)
                        );
                    }
                }

                int exitCode = runningProcess.waitFor();

                try {
                    errorReader.join(1000);
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                }

                final int code = exitCode;

                runOnUiThread(() -> {
                    appendLog(
                            "Processo encerrado. Código: " + code
                    );
                    statusText.setText("Jogo encerrado");
                    launching = false;
                    updateSelection();
                });

            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();

                runOnUiThread(() -> {
                    appendLog("Inicialização interrompida.");
                    launching = false;
                    updateSelection();
                });

            } catch (Exception e) {
                final String message = errorMessage(e);

                runOnUiThread(() -> {
                    appendLog("Falha ao iniciar: " + message);
                    statusText.setText("Falha ao iniciar");
                    launching = false;
                    updateSelection();
                });
            }
        });

        launchThread.setName("PocketX86-Launcher");
        launchThread.start();
    }

    private void readProcessStream(
            InputStream stream,
            String prefix
    ) {
        try (BufferedReader reader =
                     new BufferedReader(
                             new InputStreamReader(stream)
                     )) {

            String line;

            while ((line = reader.readLine()) != null) {
                final String message = prefix + line;

                runOnUiThread(
                        () -> appendLog(message)
                );
            }

        } catch (IOException e) {
            runOnUiThread(
                    () -> appendLog(
                            "Erro lendo saída: " + errorMessage(e)
                    )
            );
        }
    }

    private void checkRuntimeStatus() {
        try {
            RuntimeStatus runtime = new RuntimeStatus(this);

            runtimeStatus.setText(runtime.shortStatus());
            runtimeStatus.setTextColor(runtime.statusColor());

            runtimeStatus.setOnClickListener(v ->
                    new AlertDialog.Builder(this)
                            .setTitle("Status do Runtime")
                            .setMessage(runtime.detailedReport())
                            .setPositiveButton("OK", null)
                            .show()
            );

        } catch (Exception e) {
            runtimeStatus.setText("Erro verificando runtime");
            appendLog(
                    "Erro no status: " + errorMessage(e)
            );
        }
    }

    private String getFileName(Uri uri) {
        String name = "game.exe";

        try (Cursor cursor =
                     getContentResolver().query(
                             uri,
                             null,
                             null,
                             null,
                             null
                     )) {

            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(
                        OpenableColumns.DISPLAY_NAME
                );

                if (index >= 0) {
                    String value = cursor.getString(index);

                    if (value != null && !value.trim().isEmpty()) {
                        name = value;
                    }
                }
            }

        } catch (Exception ignored) {
            // Usa o nome padrão.
        }

        return name.replaceAll(
                "[^a-zA-Z0-9._-]",
                "_"
        );
    }

    private String errorMessage(Exception e) {
        String message = e.getMessage();

        return message == null || message.trim().isEmpty()
                ? e.getClass().getSimpleName()
                : message;
    }

    private void showToast(String message) {
        Toast.makeText(
                this,
                message,
                Toast.LENGTH_LONG
        ).show();
    }

    private void appendLog(String message) {
        if (logView == null) return;

        String time = new java.text.SimpleDateFormat(
                "HH:mm:ss",
                Locale.getDefault()
        ).format(new java.util.Date());

        logView.append(
                "[" + time + "] " + message + "\n"
        );
    }
}
