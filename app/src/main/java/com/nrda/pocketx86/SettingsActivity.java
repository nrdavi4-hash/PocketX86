package com.nrda.pocketx86;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Configurações globais do PocketX86.
 * Aplicadas como padrão para novos jogos e como fallback no launcher.
 */
public class SettingsActivity extends Activity {

    private SettingsManager settings;

    private Spinner presetSpinner;
    private Spinner graphicsSpinner;
    private CheckBox showLogsCheck;
    private CheckBox box64LogCheck;
    private CheckBox wineDebugCheck;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        settings = new SettingsManager(this);
        buildUi();
        loadValues();
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(24, 28, 24, 24);
        root.setBackgroundColor(0xFF0D1117);

        TextView title = new TextView(this);
        title.setText("Configurações");
        title.setTextSize(24);
        title.setTextColor(0xFFFFFFFF);
        title.setPadding(0, 0, 0, 20);
        root.addView(title);

        // --- Box64 Preset ---
        root.addView(sectionLabel("Preset Box64 padrão"));
        presetSpinner = new Spinner(this);
        ArrayAdapter<String> presetAdapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_dropdown_item,
                new String[]{"PERFORMANCE", "STABILITY", "COMPATIBILITY"});
        presetSpinner.setAdapter(presetAdapter);
        root.addView(presetSpinner);
        root.addView(hint("Performance = mais FPS · Stability = menos crash · Compatibility = interpretador"));

        // --- Graphics ---
        root.addView(sectionLabel("Backend gráfico padrão"));
        graphicsSpinner = new Spinner(this);
        ArrayAdapter<String> gfxAdapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_dropdown_item,
                new String[]{"DXVK", "VKD3D", "WINE_D3D"});
        graphicsSpinner.setAdapter(gfxAdapter);
        root.addView(graphicsSpinner);
        root.addView(hint("DXVK = DirectX 9/10/11 · VKD3D = DirectX 12 · WineD3D = OpenGL (legado)"));

        // --- Logs ---
        root.addView(sectionLabel("Logs"));
        showLogsCheck = new CheckBox(this);
        showLogsCheck.setText("Mostrar log na tela principal");
        showLogsCheck.setTextColor(0xFFE4EDF2);
        root.addView(showLogsCheck);

        box64LogCheck = new CheckBox(this);
        box64LogCheck.setText("Box64 log (BOX64_LOG=1)");
        box64LogCheck.setTextColor(0xFFE4EDF2);
        root.addView(box64LogCheck);

        wineDebugCheck = new CheckBox(this);
        wineDebugCheck.setText("Wine debug (mais lento, útil para crash)");
        wineDebugCheck.setTextColor(0xFFE4EDF2);
        root.addView(wineDebugCheck);

        // --- Runtime info ---
        root.addView(sectionLabel("Runtime"));
        TextView runtimeInfo = new TextView(this);
        runtimeInfo.setText(buildRuntimeSummary());
        runtimeInfo.setTextColor(0xFF8B949E);
        runtimeInfo.setTextSize(12);
        runtimeInfo.setPadding(0, 4, 0, 16);
        root.addView(runtimeInfo);

        // --- Buttons ---
        Button save = new Button(this);
        save.setText("Salvar");
        save.setTextColor(0xFFFFFFFF);
        save.setBackgroundColor(0xFF238636);
        save.setOnClickListener(v -> {
            saveValues();
            Toast.makeText(this, "Configurações salvas", Toast.LENGTH_SHORT).show();
            finish();
        });
        root.addView(save);

        Button back = new Button(this);
        back.setText("Voltar");
        back.setTextColor(0xFFFFFFFF);
        back.setBackgroundColor(0xFF21262D);
        back.setOnClickListener(v -> finish());
        root.addView(back);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);
        setContentView(scroll);
    }

    private TextView sectionLabel(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(0xFF63D5C7);
        t.setTextSize(13);
        t.setPadding(0, 18, 0, 6);
        return t;
    }

    private TextView hint(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(0xFF6E7681);
        t.setTextSize(11);
        t.setPadding(0, 2, 0, 8);
        return t;
    }

    private void loadValues() {
        setSpinnerValue(presetSpinner, settings.getDefaultBox64Preset());
        setSpinnerValue(graphicsSpinner, settings.getDefaultGraphics());
        showLogsCheck.setChecked(settings.isShowLogs());
        box64LogCheck.setChecked(settings.isBox64Log());
        wineDebugCheck.setChecked(settings.isWineDebug());
    }

    private void saveValues() {
        settings.setDefaultBox64Preset((String) presetSpinner.getSelectedItem());
        settings.setDefaultGraphics((String) graphicsSpinner.getSelectedItem());
        settings.setShowLogs(showLogsCheck.isChecked());
        settings.setBox64Log(box64LogCheck.isChecked());
        settings.setWineDebug(wineDebugCheck.isChecked());
    }

    private void setSpinnerValue(Spinner spinner, String value) {
        for (int i = 0; i < spinner.getCount(); i++) {
            if (spinner.getItemAtPosition(i).toString().equalsIgnoreCase(value)) {
                spinner.setSelection(i);
                return;
            }
        }
    }

    private String buildRuntimeSummary() {
        java.io.File home = new java.io.File(getFilesDir(), "pocketx86");
        boolean rootfs = new java.io.File(home, "runtime/rootfs/usr/bin/env").isFile()
                || new java.io.File(home, "rootfs/usr/bin/env").isFile();
        boolean proot = new java.io.File(home, "runtime/bin/proot").canExecute()
                || new java.io.File(home, "bin/proot").canExecute();
        boolean box64 = new java.io.File(home, "runtime/rootfs/usr/bin/box64").isFile()
                || new java.io.File(home, "rootfs/usr/bin/box64").isFile();
        boolean wine = new java.io.File(home, "runtime/rootfs/opt/wine/bin/wine").isFile()
                || new java.io.File(home, "rootfs/opt/wine/bin/wine").isFile();

        return "RootFS: " + (rootfs ? "OK" : "ausente")
                + " · PRoot: " + (proot ? "OK" : "ausente")
                + " · Box64: " + (box64 ? "OK" : "ausente")
                + " · Wine: " + (wine ? "OK" : "ausente")
                + "\n\nPasta do runtime:\n" + home.getAbsolutePath();
    }
}
