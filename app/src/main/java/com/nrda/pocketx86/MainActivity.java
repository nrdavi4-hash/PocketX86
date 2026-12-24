package com.nrda.pocketx86;

import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.DocumentsContract;
import android.widget.Button;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

public class MainActivity extends AppCompatActivity implements GameLauncher.Callback {

    private GameLauncher gameLauncher;

    private TextView statusView;
    private TextView logView;
    private ScrollView logScroll;
    private Button btnAddExe;
    private Button btnInstallBox64;
    private Button btnStart;
    private Button btnStop;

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

        gameLauncher = new GameLauncher(this);
        gameLauncher.setCallback(this);

        pickExe = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() != RESULT_OK || result.getData() == null) {
                        return;
                    }
                    Uri uri = result.getData().getData();
                    if (uri != null) {
                        gameLauncher.importExe(uri);
                    }
                });

        btnAddExe.setOnClickListener(v -> openExePicker());
        btnInstallBox64.setOnClickListener(v -> gameLauncher.installBox64Async());
        btnStart.setOnClickListener(v -> gameLauncher.startGameAsync());
        btnStop.setOnClickListener(v -> gameLauncher.stopGame());

        btnStart.setEnabled(false);
        btnStop.setEnabled(false);

        gameLauncher.refreshBox64State();
    }

    @Override
    protected void onDestroy() {
        if (gameLauncher != null) {
            gameLauncher.shutdown();
        }
        super.onDestroy();
    }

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
            i.putExtra(
                    DocumentsContract.EXTRA_INITIAL_URI,
                    Uri.parse("content://com.android.externalstorage.documents/document/primary:"));
        }
        pickExe.launch(i);
    }

    private void updateButtons() {
        boolean boxOk = gameLauncher != null && gameLauncher.isBox64Installed();
        boolean hasExe = gameLauncher != null
                && gameLauncher.getExeFile() != null
                && gameLauncher.getExeFile().isFile();
        boolean running = gameLauncher != null && gameLauncher.isRunning();
        btnInstallBox64.setEnabled(!running);
        btnAddExe.setEnabled(!running);
        btnStart.setEnabled(boxOk && hasExe && !running);
        btnStop.setEnabled(running);
    }

    @Override
    public void onStatus(String message) {
        runOnUiThread(() -> {
            if (statusView != null) {
                statusView.setText(message);
            }
        });
    }

    @Override
    public void onLog(String line) {
        runOnUiThread(() -> {
            if (logView == null) {
                return;
            }
            if (logView.getText().length() > 80_000) {
                CharSequence cur = logView.getText();
                logView.setText(cur.subSequence(cur.length() / 2, cur.length()));
            }
            logView.append(line);
            logView.append("\n");
            if (logScroll != null) {
                logScroll.post(() -> logScroll.fullScroll(ScrollView.FOCUS_DOWN));
            }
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
