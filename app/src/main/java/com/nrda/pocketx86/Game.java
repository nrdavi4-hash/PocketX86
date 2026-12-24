package com.nrda.pocketx86;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.util.UUID;

/**
 * Representa um jogo Windows registrado na biblioteca local.
 * Inspirado no modelo de containers/jogos do Winlator e Game Hub.
 */
public class Game {

    public enum Box64Preset {
        PERFORMANCE("Performance"),
        STABILITY("Stability"),
        COMPATIBILITY("Compatibility");

        public final String label;
        Box64Preset(String label) { this.label = label; }
    }

    public enum GraphicsBackend {
        WINE_D3D("WineD3D"),
        DXVK("DXVK"),
        VKD3D("VKD3D");

        public final String label;
        GraphicsBackend(String label) { this.label = label; }
    }

    public final String id;
    public String name;
    public String exePath;          // caminho absoluto do .exe no armazenamento privado
    public String workingDir;       // pasta do jogo (para DLLs e dados)
    public String prefixName;       // nome do prefixo Wine (container)
    public Box64Preset box64Preset;
    public GraphicsBackend graphicsBackend;
    public int resolutionWidth;     // 0 = nativo
    public int resolutionHeight;
    public boolean forceFullscreen;
    public String extraEnv;         // variáveis extras no formato KEY=VALUE;KEY2=VALUE2
    public String extraArgs;        // argumentos de linha de comando
    public long lastPlayed;
    public String notes;

    public Game(String name, String exePath) {
        this.id = UUID.randomUUID().toString();
        this.name = name;
        this.exePath = exePath;
        this.workingDir = new File(exePath).getParent();
        this.prefixName = "default";
        this.box64Preset = Box64Preset.PERFORMANCE;
        this.graphicsBackend = GraphicsBackend.DXVK;
        this.resolutionWidth = 0;
        this.resolutionHeight = 0;
        this.forceFullscreen = false;
        this.extraEnv = "";
        this.extraArgs = "";
        this.lastPlayed = 0;
        this.notes = "";
    }

    /** Construtor a partir de JSON (persistência). */
    public Game(JSONObject o) throws JSONException {
        this.id = o.optString("id", UUID.randomUUID().toString());
        this.name = o.optString("name", "Jogo");
        this.exePath = o.optString("exePath", "");
        this.workingDir = o.optString("workingDir", "");
        this.prefixName = o.optString("prefixName", "default");
        this.box64Preset = Box64Preset.valueOf(
                o.optString("box64Preset", Box64Preset.PERFORMANCE.name()));
        this.graphicsBackend = GraphicsBackend.valueOf(
                o.optString("graphicsBackend", GraphicsBackend.DXVK.name()));
        this.resolutionWidth = o.optInt("resolutionWidth", 0);
        this.resolutionHeight = o.optInt("resolutionHeight", 0);
        this.forceFullscreen = o.optBoolean("forceFullscreen", false);
        this.extraEnv = o.optString("extraEnv", "");
        this.extraArgs = o.optString("extraArgs", "");
        this.lastPlayed = o.optLong("lastPlayed", 0);
        this.notes = o.optString("notes", "");
    }

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id);
        o.put("name", name);
        o.put("exePath", exePath);
        o.put("workingDir", workingDir);
        o.put("prefixName", prefixName);
        o.put("box64Preset", box64Preset.name());
        o.put("graphicsBackend", graphicsBackend.name());
        o.put("resolutionWidth", resolutionWidth);
        o.put("resolutionHeight", resolutionHeight);
        o.put("forceFullscreen", forceFullscreen);
        o.put("extraEnv", extraEnv);
        o.put("extraArgs", extraArgs);
        o.put("lastPlayed", lastPlayed);
        o.put("notes", notes);
        return o;
    }

    public boolean isValid() {
        return exePath != null && new File(exePath).isFile();
    }

    public String getDisplayName() {
        return (name != null && !name.isEmpty()) ? name : new File(exePath).getName();
    }
}
