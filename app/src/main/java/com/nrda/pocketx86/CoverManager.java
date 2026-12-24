
package com.nrda.pocketx86;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class CoverManager {

    private static final String TAG = "PocketX86-Covers";
    private static final String API =
            "https://www.steamgriddb.com/api/v2";

    private static final String PREFS = "pocketx86_settings";
    private static final String KEY_API = "steamgriddb_api_key";

    private static final int CONNECT_TIMEOUT = 15000;
    private static final int READ_TIMEOUT = 20000;
    private static final int MAX_IMAGE_SIZE = 10 * 1024 * 1024;

    private final Context context;
    private final GameManager gameManager;
    private final ExecutorService executor;

    public interface Callback {
        void onSuccess(Game game, String coverPath);
        void onError(Game game, String message);
    }

    public CoverManager(Context context) {
        this.context = context.getApplicationContext();
        this.gameManager = new GameManager(this.context);
        this.executor = Executors.newSingleThreadExecutor();
    }

    public void saveApiKey(String apiKey) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_API, apiKey == null ? "" : apiKey.trim())
                .apply();
    }

    public boolean hasApiKey() {
        return !getApiKey().isEmpty();
    }

    private String getApiKey() {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_API, "")
                .trim();
    }

    public void searchAndDownload(Game game, Callback callback) {
        searchAndDownload(game, game.getDisplayName(), callback);
    }

    public void searchAndDownload(
            Game game,
            String searchName,
            Callback callback
    ) {
        if (game == null) {
            notifyError(callback, game, "Jogo inválido.");
            return;
        }

        String apiKey = getApiKey();

        if (apiKey.isEmpty()) {
            notifyError(callback, game,
                    "Configure sua API Key do SteamGridDB primeiro.");
            return;
        }

        if (searchName == null || searchName.trim().isEmpty()) {
            notifyError(callback, game, "Nome do jogo vazio.");
            return;
        }

        executor.execute(() -> {
            try {
                String gameId = searchGame(searchName.trim(), apiKey);

                if (gameId == null) {
                    throw new Exception(
                            "Nenhum jogo encontrado no SteamGridDB.");
                }

                String imageUrl = findCover(gameId, apiKey);

                if (imageUrl == null) {
                    throw new Exception(
                            "Nenhuma capa vertical encontrada.");
                }

                String path = downloadCover(game, imageUrl);

                game.coverPath = path;

                if (!gameManager.update(game)) {
                    gameManager.add(game);
                    gameManager.update(game);
                }

                if (callback != null) {
                    callback.onSuccess(game, path);
                }

            } catch (Exception e) {
                Log.e(TAG, "Erro buscando capa", e);
                notifyError(callback, game, e.getMessage());
            }
        });
    }

    private String searchGame(
            String name,
            String apiKey
    ) throws Exception {

        String encoded = URLEncoder.encode(
                name, StandardCharsets.UTF_8.name()
        ).replace("+", "%20");

        JSONObject response = requestJson(
                API + "/search/autocomplete/" + encoded,
                apiKey
        );

        JSONArray data = response.optJSONArray("data");

        if (data == null || data.length() == 0) {
            return null;
        }

        JSONObject first = data.getJSONObject(0);

        return first.optString("id", null);
    }

    private String findCover(
            String gameId,
            String apiKey
    ) throws Exception {

        JSONObject response = requestJson(
                API + "/grids/game/" + gameId
                        + "?dimensions=600x900,342x482"
                        + "&types=static",
                apiKey
        );

        JSONArray data = response.optJSONArray("data");

        if (data == null || data.length() == 0) {
            return null;
        }

        for (int i = 0; i < data.length(); i++) {
            JSONObject item = data.getJSONObject(i);

            String url = item.optString("url", "");

            if (url.startsWith("https://")) {
                return url;
            }
        }

        return null;
    }

    private JSONObject requestJson(
            String address,
            String apiKey
    ) throws Exception {

        HttpURLConnection connection = null;

        try {
            URL url = new URL(address);
            connection = (HttpURLConnection) url.openConnection();

            connection.setRequestMethod("GET");
            connection.setConnectTimeout(CONNECT_TIMEOUT);
            connection.setReadTimeout(READ_TIMEOUT);
            connection.setRequestProperty(
                    "Authorization", "Bearer " + apiKey
            );
            connection.setRequestProperty(
                    "Accept", "application/json"
            );

            int status = connection.getResponseCode();

            if (status == 401) {
                throw new Exception("API Key inválida.");
            }

            if (status == 429) {
                throw new Exception(
                        "Limite de requisições atingido. Tente mais tarde."
                );
            }

            if (status < 200 || status >= 300) {
                throw new Exception(
                        "Erro SteamGridDB: HTTP " + status
                );
            }

            StringBuilder result = new StringBuilder();

            try (InputStream input = connection.getInputStream()) {
                byte[] buffer = new byte[4096];
                int count;

                while ((count = input.read(buffer)) != -1) {
                    result.append(
                            new String(buffer, 0, count,
                                    StandardCharsets.UTF_8)
                    );

                    if (result.length() > 2 * 1024 * 1024) {
                        throw new Exception("Resposta muito grande.");
                    }
                }
            }

            JSONObject json = new JSONObject(result.toString());

            if (!json.optBoolean("success", false)) {
                throw new Exception(
                        "SteamGridDB não retornou sucesso."
                );
            }

            return json;

        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private String downloadCover(
            Game game,
            String imageAddress
    ) throws Exception {

        URL url = new URL(imageAddress);

        if (!"https".equalsIgnoreCase(url.getProtocol())) {
            throw new Exception("A URL da capa não é HTTPS.");
        }

        HttpURLConnection connection = null;

        FileOutputStream output = null;
        InputStream input = null;

        File temporary = null;

        try {
            connection = (HttpURLConnection) url.openConnection();
            connection.setConnectTimeout(CONNECT_TIMEOUT);
            connection.setReadTimeout(READ_TIMEOUT);
            connection.setRequestMethod("GET");

            int status = connection.getResponseCode();

            if (status < 200 || status >= 300) {
                throw new Exception(
                        "Erro ao baixar capa: HTTP " + status
                );
            }

            String contentType =
                    connection.getContentType();

            if (contentType == null ||
                    !contentType.toLowerCase().startsWith("image/")) {
                throw new Exception("O arquivo recebido não é uma imagem.");
            }

            File directory = new File(
                    context.getFilesDir(),
                    "pocketx86/covers"
            );

            if (!directory.exists() && !directory.mkdirs()) {
                throw new Exception(
                        "Não foi possível criar a pasta de capas."
                );
            }

            String safeId = game.id.replaceAll(
                    "[^a-zA-Z0-9_-]", "_"
            );

            File destination = new File(
                    directory, safeId + ".jpg"
            );

            temporary = new File(
                    directory, safeId + ".tmp"
            );

            input = new BufferedInputStream(
                    connection.getInputStream()
            );

            output = new FileOutputStream(temporary);

            byte[] buffer = new byte[8192];
            int count;
            int total = 0;

            while ((count = input.read(buffer)) != -1) {
                total += count;

                if (total > MAX_IMAGE_SIZE) {
                    throw new Exception(
                            "A imagem ultrapassou o limite de 10 MB."
                    );
                }

                output.write(buffer, 0, count);
            }

            output.flush();
            output.close();
            output = null;

            input.close();
            input = null;

            if (total == 0) {
                throw new Exception("Imagem vazia.");
            }

            if (destination.exists() && !destination.delete()) {
                throw new Exception(
                        "Não foi possível substituir a capa antiga."
                );
            }

            if (!temporary.renameTo(destination)) {
                throw new Exception(
                        "Não foi possível salvar a capa."
                );
            }

            return destination.getAbsolutePath();

        } finally {
            if (input != null) {
                try {
                    input.close();
                } catch (Exception ignored) {}
            }

            if (output != null) {
                try {
                    output.close();
                } catch (Exception ignored) {}
            }

            if (temporary != null && temporary.exists()) {
                temporary.delete();
            }

            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private void notifyError(
            Callback callback,
            Game game,
            String message
    ) {
        if (callback != null) {
            callback.onError(
                    game,
                    message == null ? "Erro desconhecido." : message
            );
        }
    }

    public void shutdown() {
        executor.shutdown();
    }
}
