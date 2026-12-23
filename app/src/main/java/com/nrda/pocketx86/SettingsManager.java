package com.nrda.pocketx86;

/** Preferências iniciais. Opções de GPU e memória ainda não alteram o runtime. */
public class SettingsManager {
    private boolean showLogs = true;
    public boolean isShowLogs() { return showLogs; }
    public void setShowLogs(boolean value) { showLogs = value; }
    public String describe() {
        return "Logs: " + (showLogs ? "ativados" : "desativados") +
               ". Opções de desempenho serão ligadas quando houver runtime real.";
    }
}
