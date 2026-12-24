
package com.nrda.pocketx86;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.util.UUID;

public class Game {

    public enum Box64Preset {
        PERFORMANCE,
        STABILITY,
        COMPATIBILITY
    }

    public enum GraphicsBackend {
        WINE_D3D,
        DXVK,
        VKD3D
    }

    public final String id;

    public String name;
    public String exePath;
    public String workingDir;
    public String prefixName;

    // Capa do jogo
    public String coverPath;

    public Box64Preset box64Preset;
    public GraphicsBackend graphicsBackend;

    public int resolutionWidth;
    public int resolutionHeight;

    public boolean forceFullscreen;

    public String extraEnv;
    public String extraArgs;

    public long lastPlayed;
    public String notes;

    public Game(String name, String exePath) {

        this.id = UUID.randomUUID().toString();

        this.name = name;
        this.exePath = exePath;

        File executable = new File(exePath);

        this.workingDir = executable.getParent();

        this.prefixName = "default";

        this.coverPath = "";

        this.box64Preset = Box64Preset.PERFORMANCE;

        this.graphicsBackend = GraphicsBackend.WINE_D3D;

        this.resolutionWidth = 0;
        this.resolutionHeight = 0;

        this.forceFullscreen = false;

        this.extraEnv = "";
        this.extraArgs = "";

        this.lastPlayed = 0;
        this.notes = "";
    }

    public Game(JSONObject object) throws JSONException {

        id = object.optString(
                "id",
                UUID.randomUUID().toString()
        );

        name = object.optString("name", "Jogo");

        exePath = object.optString("exePath", "");

        workingDir = object.optString(
                "workingDir",
                new File(exePath).getParent()
        );

        prefixName = object.optString(
                "prefixName",
                "default"
        );

        // Compatível com bibliotecas antigas
        coverPath = object.optString(
                "coverPath",
                ""
        );

        box64Preset = parseEnum(
                Box64Preset.class,
                object.optString("box64Preset"),
                Box64Preset.PERFORMANCE
        );

        graphicsBackend = parseEnum(
                GraphicsBackend.class,
                object.optString("graphicsBackend"),
                GraphicsBackend.WINE_D3D
        );

        resolutionWidth = object.optInt(
                "resolutionWidth",
                0
        );

        resolutionHeight = object.optInt(
                "resolutionHeight",
                0
        );

        forceFullscreen = object.optBoolean(
                "forceFullscreen",
                false
        );

        extraEnv = object.optString(
                "extraEnv",
                ""
        );

        extraArgs = object.optString(
                "extraArgs",
                ""
        );

        lastPlayed = object.optLong(
                "lastPlayed",
                0
        );

        notes = object.optString(
                "notes",
                ""
        );
    }

    private static <T extends Enum<T>> T parseEnum(
            Class<T> type,
            String value,
            T fallback
    ) {

        try {
            return Enum.valueOf(type, value);
        } catch (Exception e) {
            return fallback;
        }
    }

    public JSONObject toJson() throws JSONException {

        JSONObject object = new JSONObject();

        object.put("id", id);
        object.put("name", name);
        object.put("exePath", exePath);
        object.put("workingDir", workingDir);
        object.put("prefixName", prefixName);

        object.put("coverPath", coverPath);

        object.put(
                "box64Preset",
                box64Preset == null
                        ? Box64Preset.PERFORMANCE.name()
                        : box64Preset.name()
        );

        object.put(
                "graphicsBackend",
                graphicsBackend == null
                        ? GraphicsBackend.WINE_D3D.name()
                        : graphicsBackend.name()
        );

        object.put("resolutionWidth", resolutionWidth);
        object.put("resolutionHeight", resolutionHeight);

        object.put("forceFullscreen", forceFullscreen);

        object.put("extraEnv", extraEnv);
        object.put("extraArgs", extraArgs);

        object.put("lastPlayed", lastPlayed);
        object.put("notes", notes);

        return object;
    }

    public boolean hasCover() {

        if (coverPath == null || coverPath.trim().isEmpty()) {
            return false;
        }

        File cover = new File(coverPath);

        return cover.exists()
                && cover.isFile()
                && cover.canRead();
    }

    public boolean isValid() {

        if (exePath == null || exePath.isEmpty()) {
            return false;
        }

        File executable = new File(exePath);

        return executable.exists()
                && executable.isFile()
                && executable.canRead();
    }

    public String getDisplayName() {

        if (name != null && !name.trim().isEmpty()) {
            return name;
        }

        if (exePath == null || exePath.isEmpty()) {
            return "Jogo desconhecido";
        }

        return new File(exePath).getName();
    }
}
