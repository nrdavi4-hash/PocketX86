package com.nrda.pocketx86;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Preferências globais do runtime.
 * Essas opções são aplicadas como variáveis de ambiente no launcher.
 */
public class SettingsManager {

    private static final String PREFS = "pocketx86_settings";

    private final SharedPreferences prefs;

    public SettingsManager(Context context) {
        prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    // ---- Box64 ----
    public String getDefaultBox64Preset() {
        return prefs.getString("box64_preset", "PERFORMANCE");
    }

    public void setDefaultBox64Preset(String preset) {
        prefs.edit().putString("box64_preset", preset).apply();
    }

    // ---- Graphics ----
    public String getDefaultGraphics() {
        return prefs.getString("graphics_backend", "DXVK");
    }

    public void setDefaultGraphics(String backend) {
        prefs.edit().putString("graphics_backend", backend).apply();
    }

    // ---- Logs ----
    public boolean isShowLogs() {
        return prefs.getBoolean("show_logs", true);
    }

    public void setShowLogs(boolean value) {
        prefs.edit().putBoolean("show_logs", value).apply();
    }

    public boolean isBox64Log() {
        return prefs.getBoolean("box64_log", false);
    }

    public void setBox64Log(boolean value) {
        prefs.edit().putBoolean("box64_log", value).apply();
    }

    // ---- Wine ----
    public boolean isWineDebug() {
        return prefs.getBoolean("wine_debug", false);
    }

    public void setWineDebug(boolean value) {
        prefs.edit().putBoolean("wine_debug", value).apply();
    }

    // ---- Resolution default ----
    public int getDefaultWidth() {
        return prefs.getInt("res_width", 0);
    }

    public int getDefaultHeight() {
        return prefs.getInt("res_height", 0);
    }

    public void setDefaultResolution(int w, int h) {
        prefs.edit().putInt("res_width", w).putInt("res_height", h).apply();
    }

    public String describe() {
        return "Preset: " + getDefaultBox64Preset()
                + " | GPU: " + getDefaultGraphics()
                + " | Logs: " + (isShowLogs() ? "sim" : "não");
    }
}
