
package com.nrda.pocketx86;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {

    private static final int REQUEST_EXE = 1001;
    private static final int MAX_LOG_LINES = 40;

    private LinearLayout rootLayout;
    private TextView statusText;
    private TextView logText;
    private ScrollView logScroll;

    private Button addButton;
    private Button startButton;
    private Button stopButton;

    private final Handler handler =
            new Handler(Looper.getMainLooper());

    private final ExecutorService executor =
            Executors.newSingleThreadExecutor();

    private GameLauncher gameLauncher;
    private File selectedExe;
    private volatile boolean busy = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        gameLauncher = new GameLauncher(this);

        createInterface();

        appendLog("PocketX86 iniciado.");
        appendLog("Preparando runtime...");

        initializeRuntime();
    }

    private void createInterface() {
        rootLayout = new LinearLayout(this);
        rootLayout.setOrientation(LinearLayout.VERTICAL);
        rootLayout.setPadding(24, 24, 24, 24);
        rootLayout.setBackgroundColor(0xFF10141C);

        TextView title = new TextView(this);
        title.setText("PocketX86");
        title.setTextSize(28);
        title.setTextColor(0xFFFFFFFF);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, 20, 0, 20);

        statusText = new TextView(this);
        statusText.setText("Preparando...");
        statusText.setTextSize(15);
        statusText.setTextColor(0xFF80CBC4);
        statusText.setPadding(0, 12, 0, 20);

        addButton = createButton("Adicionar jogo EXE");
        startButton = createButton("Iniciar jogo");
        stopButton = createButton("Parar processo");

        startButton.setEnabled(false);
        stopButton.setEnabled(false);

        addButton.setOnClickListener(v -> selectExe());

        startButton.setOnClickListener(v -> startGame());

        stopButton.setOnClickListener(v -> stopGame());

        logScroll = new ScrollView(this);

        logText = new TextView(this);
        logText.setTextColor(0xFFE0E0E0);
        logText.setTextSize(12);
        logText.setPadding(12, 12, 12, 12);

        logScroll.addView(logText);

        rootLayout.addView(title);
        rootLayout.addView(statusText);
        rootLayout.addView(addButton);
        rootLayout.addView(startButton);
        rootLayout.addView(stopButton);

        LinearLayout.LayoutParams logParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        0,
                        1
                );

        logParams.topMargin = 20;

        rootLayout.addView(logScroll, logParams);

        setContentView(rootLayout);
    }

    private Button createButton(String text) {
        Button button = new Button(this);
        button.setText(text);

        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );

        params.bottomMargin = 10;

        button.setLayoutParams(params);

        return button;
    }

    private void initializeRuntime() {
        setStatus("Instalando scripts...");

        executor.execute(() -> {
            try {
                RuntimeInstaller.installScripts(this);

                handler.post(() ->
                        appendLog("Scripts instalados.")
                );

                File rootfs = RootfsInstaller.getRootfsDir(this);

                if (rootfs == null || !rootfs.isDirectory()
                        || rootfs.list() == null
                        || rootfs.list().length == 0) {

                    handler.post(() -> {
                        appendLog("RootFS Debian não encontrado.");
                        setStatus("Instalando Debian ARM64...");
                    });

                    RootfsInstaller installer =
                            new RootfsInstaller(this);

                    installer.install(new RootfsInstaller.Callback() {
                        @Override
                        public void onProgress(String message) {
                            appendLog(message);
                        }

                        @Override
                        public void onComplete(File installedRootfs) {
                            handler.post(() -> {
                                appendLog("Debian ARM64 instalado.");
                                runtimeReady();
                            });
                        }

                        @Override
                        public void onError(String error) {
                            handler.post(() -> {
                                appendLog("ERRO ROOTFS: " + error);
                                setStatus("Falha na instalação.");
                            });
                        }
                    });

                } else {
                    handler.post(() -> {
                        appendLog("RootFS Debian encontrado.");
                        runtimeReady();
                    });
                }

            } catch (Exception e) {
                handler.post(() -> {
                    appendLog("ERRO: " + e.getMessage());
                    setStatus("Erro ao preparar runtime.");
                });
            }
        });
    }

    private void runtimeReady() {
        setStatus("Runtime preparado.");
        appendLog("Verificando PRoot e runtime...");

        try {
            if (!gameLauncher.validateRuntime()) {
                appendLog("Runtime incompleto.");
                return;
            }

            appendLog("PRoot e RootFS encontrados.");
            setStatus("Pronto para adicionar um jogo.");

            startButton.setEnabled(selectedExe != null);

        } catch (Exception e) {
            appendLog("ERRO: " + e.getMessage());
            setStatus("Erro no runtime.");
        }
    }

    private void selectExe() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.setType("*/*");
        intent.addCategory(Intent.CATEGORY_OPENABLE);

        startActivityForResult(intent, REQUEST_EXE);
    }

    @Override
    protected void onActivityResult(
            int requestCode,
            int resultCode,
            Intent data
    ) {
        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode != REQUEST_EXE ||
                resultCode != RESULT_OK ||
                data == null ||
                data.getData() == null) {
            return;
        }

        Uri uri = data.getData();

        executor.execute(() -> {
            try {
                File gamesDir = new File(
                        RuntimeInstaller.getHome(this),
                        "games"
                );

                if (!gamesDir.exists() && !gamesDir.mkdirs()) {
                    throw new IOException("Não foi possível criar games.");
                }

                String fileName = "game_" +
                        System.currentTimeMillis() + ".exe";

                File output = new File(gamesDir, fileName);

                try (
                        InputStream input =
                                getContentResolver().openInputStream(uri);
                        FileOutputStream out =
                                new FileOutputStream(output)
                ) {
                    if (input == null) {
                        throw new IOException("Não foi possível abrir o arquivo.");
                    }

                    byte[] buffer = new byte[8192];
                    int length;

                    while ((length = input.read(buffer)) != -1) {
                        out.write(buffer, 0, length);
                    }
                }

                handler.post(() -> {
                    selectedExe = output;
                    appendLog("Jogo adicionado: " + output.getName());
                    appendLog("Tamanho: " + output.length() + " bytes");
                    startButton.setEnabled(
                            gameLauncher.validateRuntime()
                    );
                    setStatus("Jogo selecionado.");
                });

            } catch (Exception e) {
                handler.post(() -> {
                    appendLog("ERRO ao adicionar jogo: " + e.getMessage());
                    Toast.makeText(
                            this,
                            "Falha ao adicionar EXE",
                            Toast.LENGTH_LONG
                    ).show();
                });
            }
        });
    }

    private void startGame() {
        if (busy || selectedExe == null) {
            return;
        }

        if (!selectedExe.isFile()) {
            appendLog("ERRO: arquivo EXE não encontrado.");
            return;
        }

        busy = true;
        startButton.setEnabled(false);
        stopButton.setEnabled(true);

        setStatus("Iniciando jogo...");
        appendLog("Preparando execução...");

        executor.execute(() -> {
            try {
                Process process = gameLauncher.launch(
                        selectedExe,
                        new GameLauncher.Callback() {

                            @Override
                            public void onStarted(String message) {
                                handler.post(() -> appendLog(message));
                            }

                            @Override
                            public void onOutput(String line) {
                                handler.post(() -> appendLog(line));
                            }

                            @Override
                            public void onFinished(int exitCode) {
                                handler.post(() -> {
                                    appendLog(
                                            "Processo finalizado. Código: " +
                                                    exitCode
                                    );

                                    busy = false;
                                    stopButton.setEnabled(false);
                                    startButton.setEnabled(
                                            selectedExe != null
                                    );

                                    setStatus("Processo encerrado.");
                                });
                            }

                            @Override
                            public void onError(String error) {
                                handler.post(() ->
                                        appendLog("ERRO: " + error)
                                );
                            }
                        }
                );

                if (process == null) {
                    throw new IOException("Processo não iniciado.");
                }

            } catch (Exception e) {
                handler.post(() -> {
                    appendLog("ERRO AO INICIAR: " + e.getMessage());
                    busy = false;
                    stopButton.setEnabled(false);
                    startButton.setEnabled(true);
                    setStatus("Falha ao iniciar.");
                });
            }
        });
    }

    private void stopGame() {
        try {
            gameLauncher.stop();
            appendLog("Solicitando parada do processo...");
        } catch (Exception e) {
            appendLog("Erro ao parar: " + e.getMessage());
        }
    }

    private void setStatus(String message) {
        handler.post(() -> statusText.setText(message));
    }

    private void appendLog(String message) {
        handler.post(() -> {
            String[] lines = logText.getText().toString().split("\n");

            StringBuilder builder = new StringBuilder();

            int start = Math.max(0, lines.length - MAX_LOG_LINES + 1);

            for (int i = start; i < lines.length; i++) {
                if (!lines[i].isEmpty()) {
                    builder.append(lines[i]).append("\n");
                }
            }

            builder.append(message).append("\n");

            logText.setText(builder.toString());

            logScroll.post(() ->
                    logScroll.fullScroll(View.FOCUS_DOWN)
            );
        });
    }

    @Override
    protected void onDestroy() {
        if (gameLauncher != null) {
            gameLauncher.shutdown();
        }

        executor.shutdownNow();

        super.onDestroy();
    }
}
