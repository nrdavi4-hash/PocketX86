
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

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.Map;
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
    private Button installBox64Button;

    private final Handler handler =
            new Handler(Looper.getMainLooper());

    private final ExecutorService executor =
            Executors.newSingleThreadExecutor();

    private GameLauncher gameLauncher;

    private File selectedExe;

    private volatile boolean busy = false;
    private volatile boolean installingBox64 = false;

    private volatile Process box64Process;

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

        installBox64Button =
                createButton("Instalar Box64");

        startButton = createButton("Iniciar jogo");

        stopButton = createButton("Parar processo");

        installBox64Button.setEnabled(false);
        startButton.setEnabled(false);
        stopButton.setEnabled(false);

        addButton.setOnClickListener(v -> selectExe());

        installBox64Button.setOnClickListener(
                v -> installBox64()
        );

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
        rootLayout.addView(installBox64Button);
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

    // ------------------------------------------
    // RUNTIME
    // ------------------------------------------

    private void initializeRuntime() {

        setStatus("Instalando scripts...");

        executor.execute(() -> {

            try {

                RuntimeInstaller.installScripts(this);

                appendLog("Scripts instalados.");

                File rootfs =
                        RootfsInstaller.getRootfsDir(this);

                if (rootfs == null
                        || !rootfs.isDirectory()
                        || rootfs.list() == null
                        || rootfs.list().length == 0) {

                    appendLog("RootFS Debian não encontrado.");

                    setStatus("Instalando Debian ARM64...");

                    RootfsInstaller installer =
                            new RootfsInstaller(this);

                    installer.install(
                            new RootfsInstaller.Callback() {

                        @Override
                        public void onProgress(String message) {
                            appendLog(message);
                        }

                        @Override
                        public void onComplete(File installedRootfs) {

                            handler.post(() -> {
                                appendLog(
                                        "Debian ARM64 instalado."
                                );

                                runtimeReady();
                            });
                        }

                        @Override
                        public void onError(String error) {

                            handler.post(() -> {
                                appendLog(
                                        "ERRO ROOTFS: " + error
                                );

                                setStatus(
                                        "Falha na instalação."
                                );
                            });
                        }
                    });

                } else {

                    appendLog("RootFS Debian encontrado.");

                    handler.post(this::runtimeReady);
                }

            } catch (Exception e) {

                appendLog("ERRO: " + e.getMessage());

                setStatus("Erro ao preparar runtime.");
            }
        });
    }

    private void runtimeReady() {

        setStatus("Verificando runtime...");

        appendLog("Verificando PRoot e runtime...");

        try {

            if (!gameLauncher.validateRuntime()) {

                appendLog("Runtime incompleto.");

                setStatus("Runtime incompleto.");

                return;
            }

            appendLog("PRoot e RootFS encontrados.");

            boolean box64Installed =
                    RuntimeInstaller.isBox64Installed(this);

            if (box64Installed) {

                appendLog("Box64 encontrado.");

                installBox64Button.setText(
                        "Box64 instalado"
                );

                installBox64Button.setEnabled(false);

            } else {

                appendLog("Box64 ainda não instalado.");

                installBox64Button.setText(
                        "Instalar Box64"
                );

                installBox64Button.setEnabled(true);
            }

            setStatus("Runtime preparado.");

            startButton.setEnabled(
                    selectedExe != null && box64Installed
            );

        } catch (Exception e) {

            appendLog("ERRO: " + e.getMessage());

            setStatus("Erro no runtime.");
        }
    }

    // ------------------------------------------
    // INSTALAR BOX64
    // ------------------------------------------

    private void installBox64() {

        if (busy || installingBox64) {
            return;
        }

        if (RuntimeInstaller.isBox64Installed(this)) {

            appendLog("Box64 já está instalado.");

            installBox64Button.setEnabled(false);

            return;
        }

        File rootfs =
                RuntimeInstaller.getRootfs(this);

        File installer =
                RuntimeInstaller.getBox64Installer(this);

        File proot = new File(
                getApplicationInfo().nativeLibraryDir,
                "libproot.so"
        );

        if (!rootfs.isDirectory()) {

            appendLog("ERRO: RootFS não encontrado.");

            return;
        }

        if (!installer.isFile() || installer.length() == 0) {

            appendLog("ERRO: install-box64.sh não encontrado.");

            return;
        }

        if (!proot.isFile() || !proot.canExecute()) {

            appendLog("ERRO: PRoot ausente ou sem execução.");

            return;
        }

        File home = RuntimeInstaller.getHome(this);

        File tempDirectory = new File(
                getCacheDir(),
                "proot-tmp"
        );

        if (!tempDirectory.exists()
                && !tempDirectory.mkdirs()) {

            appendLog("ERRO: Não foi possível criar pasta temporária.");

            return;
        }

        installingBox64 = true;

        installBox64Button.setEnabled(false);
        addButton.setEnabled(false);
        startButton.setEnabled(false);
        stopButton.setEnabled(true);

        setStatus("Instalando Box64...");

        appendLog("================================");
        appendLog("Iniciando instalação do Box64...");
        appendLog("Preparando Debian ARM64...");

        executor.execute(() -> {

            Process process = null;

            try {

                String[] command = {
                        proot.getAbsolutePath(),

                        "--kill-on-exit",
                        "-0",

                        "-r",
                        rootfs.getAbsolutePath(),

                        "-b", "/dev",
                        "-b", "/proc",
                        "-b", "/sys",

                        "-b",
                        home.getAbsolutePath() + ":/pocketx86",

                        "-w",
                        "/root",

                        "/bin/sh",

                        "/pocketx86/scripts/install-box64.sh"
                };

                ProcessBuilder builder =
                        new ProcessBuilder(command);

                builder.directory(home);

                builder.redirectErrorStream(true);

                Map<String, String> env =
                        builder.environment();

                env.put(
                        "HOME",
                        "/root"
                );

                env.put(
                        "PATH",
                        "/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin"
                );

                env.put(
                        "DEBIAN_FRONTEND",
                        "noninteractive"
                );

                env.put(
                        "PROOT_TMP_DIR",
                        tempDirectory.getAbsolutePath()
                );

                process = builder.start();

                box64Process = process;

                handler.post(() ->
                        appendLog("Processo de instalação iniciado.")
                );

                try (
                        BufferedReader reader =
                                new BufferedReader(
                                        new InputStreamReader(
                                                process.getInputStream()
                                        )
                                )
                ) {

                    String line;

                    while ((line = reader.readLine()) != null) {

                        appendLog("[Box64] " + line);
                    }
                }

                int exitCode = process.waitFor();

                box64Process = null;

                if (exitCode == 0) {

                    handler.post(() -> {

                        appendLog(
                                "Instalador Box64 finalizado."
                        );

                        if (RuntimeInstaller.isBox64Installed(
                                MainActivity.this
                        )) {

                            appendLog(
                                    "Box64 encontrado no RootFS."
                            );

                            installBox64Button.setText(
                                    "Box64 instalado"
                            );

                            installBox64Button.setEnabled(false);

                            setStatus("Box64 instalado!");

                            startButton.setEnabled(
                                    selectedExe != null
                            );

                        } else {

                            appendLog(
                                    "ERRO: executável Box64 não localizado."
                            );

                            installBox64Button.setEnabled(true);

                            setStatus(
                                    "Verificação do Box64 falhou."
                            );
                        }

                    });

                } else {

                    handler.post(() -> {

                        appendLog(
                                "Falha na instalação. Código: "
                                        + exitCode
                        );

                        installBox64Button.setEnabled(true);

                        setStatus(
                                "Falha ao instalar Box64."
                        );
                    });
                }

            } catch (Exception e) {

                handler.post(() -> {

                    appendLog(
                            "ERRO BOX64: " + e.getMessage()
                    );

                    installBox64Button.setEnabled(true);

                    setStatus(
                            "Erro na instalação do Box64."
                    );
                });

            } finally {

                box64Process = null;
                installingBox64 = false;

                handler.post(() -> {

                    addButton.setEnabled(true);
                    stopButton.setEnabled(false);

                    if (RuntimeInstaller.isBox64Installed(
                            MainActivity.this
                    )) {

                        startButton.setEnabled(
                                selectedExe != null
                        );

                    } else {

                        startButton.setEnabled(false);
                        installBox64Button.setEnabled(true);
                    }
                });
            }
        });
    }

    // ------------------------------------------
    // SELECIONAR JOGO
    // ------------------------------------------

    private void selectExe() {

        Intent intent =
                new Intent(Intent.ACTION_OPEN_DOCUMENT);

        intent.setType("*/*");

        intent.addCategory(
                Intent.CATEGORY_OPENABLE
        );

        startActivityForResult(
                intent,
                REQUEST_EXE
        );
    }

    @Override
    protected void onActivityResult(
            int requestCode,
            int resultCode,
            Intent data
    ) {

        super.onActivityResult(
                requestCode,
                resultCode,
                data
        );

        if (requestCode != REQUEST_EXE
                || resultCode != RESULT_OK
                || data == null
                || data.getData() == null) {

            return;
        }

        Uri uri = data.getData();

        executor.execute(() -> {

            try {

                File gamesDir = new File(
                        RuntimeInstaller.getHome(this),
                        "games"
                );

                if (!gamesDir.exists()
                        && !gamesDir.mkdirs()) {

                    throw new IOException(
                            "Não foi possível criar games."
                    );
                }

                String fileName =
                        "game_" +
                        System.currentTimeMillis() +
                        ".exe";

                File output = new File(
                        gamesDir,
                        fileName
                );

                try (
                        InputStream input =
                                getContentResolver()
                                        .openInputStream(uri);

                        FileOutputStream out =
                                new FileOutputStream(output)
                ) {

                    if (input == null) {

                        throw new IOException(
                                "Não foi possível abrir o arquivo."
                        );
                    }

                    byte[] buffer = new byte[8192];

                    int length;

                    while ((length = input.read(buffer)) != -1) {

                        out.write(buffer, 0, length);
                    }
                }

                handler.post(() -> {

                    selectedExe = output;

                    appendLog(
                            "Jogo adicionado: " +
                                    output.getName()
                    );

                    appendLog(
                            "Tamanho: " +
                                    output.length() +
                                    " bytes"
                    );

                    startButton.setEnabled(
                            gameLauncher.validateRuntime()
                                    && RuntimeInstaller.isBox64Installed(this)
                    );

                    setStatus("Jogo selecionado.");
                });

            } catch (Exception e) {

                handler.post(() -> {

                    appendLog(
                            "ERRO ao adicionar jogo: " +
                                    e.getMessage()
                    );

                    Toast.makeText(
                            this,
                            "Falha ao adicionar EXE",
                            Toast.LENGTH_LONG
                    ).show();
                });
            }
        });
    }

    // ------------------------------------------
    // INICIAR JOGO
    // ------------------------------------------

    private void startGame() {

        if (busy || installingBox64 || selectedExe == null) {
            return;
        }

        if (!RuntimeInstaller.isBox64Installed(this)) {

            appendLog("Instale o Box64 antes de iniciar o jogo.");

            return;
        }

        if (!selectedExe.isFile()) {

            appendLog("ERRO: arquivo EXE não encontrado.");

            return;
        }

        busy = true;

        startButton.setEnabled(false);
        installBox64Button.setEnabled(false);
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

                        handler.post(() ->
                                appendLog(message)
                        );
                    }

                    @Override
                    public void onOutput(String line) {

                        handler.post(() ->
                                appendLog(line)
                        );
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

                            installBox64Button.setEnabled(
                                    !RuntimeInstaller.isBox64Installed(
                                            MainActivity.this
                                    )
                            );

                            startButton.setEnabled(
                                    selectedExe != null
                                            && RuntimeInstaller.isBox64Installed(
                                                    MainActivity.this
                                            )
                            );

                            setStatus("Processo encerrado.");
                        });
                    }

                    @Override
                    public void onError(String error) {

                        handler.post(() -> {

                            appendLog("ERRO: " + error);

                            busy = false;

                            stopButton.setEnabled(false);

                            startButton.setEnabled(
                                    selectedExe != null
                            );
                        });
                    }
                });

                if (process == null) {

                    throw new IOException(
                            "Processo não iniciado."
                    );
                }

            } catch (Exception e) {

                handler.post(() -> {

                    appendLog(
                            "ERRO AO INICIAR: " +
                                    e.getMessage()
                    );

                    busy = false;

                    stopButton.setEnabled(false);

                    startButton.setEnabled(
                            selectedExe != null
                                    && RuntimeInstaller.isBox64Installed(this)
                    );

                    setStatus("Falha ao iniciar.");
                });
            }
        });
    }

    // ------------------------------------------
    // PARAR PROCESSO
    // ------------------------------------------

    private void stopGame() {

        Process installer = box64Process;

        if (installer != null && installer.isAlive()) {

            installer.destroy();

            if (installer.isAlive()) {
                installer.destroyForcibly();
            }

            appendLog("Parando instalação do Box64...");
        }

        gameLauncher.stop();

        busy = false;

        stopButton.setEnabled(false);

        appendLog("Solicitando parada do processo...");
    }

    // ------------------------------------------
    // INTERFACE
    // ------------------------------------------

    private void setStatus(String message) {

        handler.post(() ->
                statusText.setText(message)
        );
    }

    private void appendLog(String message) {

        handler.post(() -> {

            String[] lines =
                    logText.getText()
                            .toString()
                            .split("\n");

            StringBuilder builder =
                    new StringBuilder();

            int start = Math.max(
                    0,
                    lines.length - MAX_LOG_LINES + 1
            );

            for (int i = start; i < lines.length; i++) {

                if (!lines[i].isEmpty()) {

                    builder.append(lines[i])
                            .append("\n");
                }
            }

            builder.append(message)
                    .append("\n");

            logText.setText(builder.toString());

            logScroll.post(() ->
                    logScroll.fullScroll(
                            View.FOCUS_DOWN
                    )
            );
        });
    }

    // ------------------------------------------
    // ENCERRAR
    // ------------------------------------------

    @Override
    protected void onDestroy() {

        Process installer = box64Process;

        if (installer != null) {
            installer.destroy();
        }

        if (gameLauncher != null) {
            gameLauncher.shutdown();
        }

        executor.shutdownNow();

        super.onDestroy();
    }
}
