package com.nrda.pocketx86;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Button;
import android.widget.ScrollView;
import android.widget.TextView;

public class MainActivity extends Activity implements GameLauncher.Callback {

    private static final int PICK_EXE = 1;

    private GameLauncher gameLauncher;
    private TextView statusView;
    private TextView logView;
    private ScrollView logScroll;
    private Button btnAddExe;
    private Button btnInstallBox64;
    private Button btnStart;
    private Button btnStop;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_game_launcher);

        statusView = findViewById(R.id.statusText);
        logView = findViewById(R.id.logText);
        logScroll = findViewById(R.id.logScroll);
        btnAddExe = findViewById(R.id.btnAddExe);
        btnInstallBox64 = findViewById(R.id.btnInstallBox64);
        btnStart = findViewById(R.id.btnStart);
        btnStop = findViewById(R.id.btnStop);

        gameLauncher = new GameLauncher(this);
        gameLauncher.setCallback(this);

        btnAddExe.setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            startActivityForResult(i, PICK_EXE);
        });
        btnInstallBox64.setOnClickListener(v -> gameLauncher.installBox64Async());
        btnStart.setOnClickListener(v -> gameLauncher.startGameAsync());
        btnStop.setOnClickListener(v -> gameLauncher.stopGame());

        btnStart.setEnabled(false);
        btnStop.setEnabled(false);
        gameLauncher.refreshBox64State();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == PICK_EXE && resultCode == RESULT_OK && data != null) {
            Uri uri = data.getData();
            if (uri != null) gameLauncher.importExe(uri);
        }
    }

    @Override
    protected void onDestroy() {
        if (gameLauncher != null) gameLauncher.shutdown();
        super.onDestroy();
    }

    private void updateButtons() {
        boolean running = gameLauncher.isRunning();
        boolean ready = gameLauncher.isBox64Installed()
                && gameLauncher.getExeFile() != null
                && gameLauncher.getExeFile().isFile();
        btnInstallBox64.setEnabled(!running);
        btnAddExe.setEnabled(!running);
        btnStart.setEnabled(ready && !running);
        btnStop.setEnabled(running);
    }

    @Override
    public void onStatus(String message) {
        runOnUiThread(() -> statusView.setText(message));
    }

    @Override
    public void onLog(String line) {
        runOnUiThread(() -> {
            if (logView.getText().length() > 80_000) {
                CharSequence cur = logView.getText();
                logView.setText(cur.subSequence(cur.length() / 2, cur.length()));
            }
            logView.append(line + "\n");
            logScroll.post(() -> logScroll.fullScroll(ScrollView.FOCUS_DOWN));
        });
    }

    @Override
    public void onBox64Installed(boolean ok) {
        runOnUiThread(this::updateButtons);
    }

    @Override
    public void onProcessFinished(int exitCode) {
        runOnUiThread(this::updateButtons);
    }
}
