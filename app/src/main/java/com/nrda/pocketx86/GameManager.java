
package com.nrda.pocketx86;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public final class GameManager {

    private static final String PREFS = "pocketx86_games";
    private static final String KEY_LIBRARY = "library";

    private final SharedPreferences prefs;
    private final List<Game> games = new ArrayList<>();

    public GameManager(Context context) {
        prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);

        load();
    }

    public synchronized List<Game> getGames() {
        return Collections.unmodifiableList(
                new ArrayList<>(games)
        );
    }

    public synchronized Game findById(String id) {

        if (id == null) return null;

        for (Game game : games) {
            if (id.equals(game.id)) {
                return game;
            }
        }

        return null;
    }

    public synchronized Game findByPath(String path) {

        if (path == null) return null;

        for (Game game : games) {
            if (path.equals(game.exePath)) {
                return game;
            }
        }

        return null;
    }

    public synchronized boolean add(Game game) {

        if (game == null || game.exePath == null) {
            return false;
        }

        Game existing = findByPath(game.exePath);

        if (existing != null) {
            existing.name = game.name;
            existing.workingDir = game.workingDir;
            save();
            return true;
        }

        games.add(game);
        save();

        return true;
    }

    public synchronized boolean update(Game game) {

        if (game == null) return false;

        for (int i = 0; i < games.size(); i++) {

            if (games.get(i).id.equals(game.id)) {

                games.set(i, game);
                save();

                return true;
            }
        }

        return false;
    }

    public synchronized boolean remove(String id) {

        if (id == null) return false;

        for (int i = 0; i < games.size(); i++) {

            if (games.get(i).id.equals(id)) {

                games.remove(i);
                save();

                return true;
            }
        }

        return false;
    }

    public synchronized void markPlayed(String id) {

        Game game = findById(id);

        if (game != null) {
            game.lastPlayed = System.currentTimeMillis();
            save();
        }
    }

    public synchronized void sortByLastPlayed() {

        Collections.sort(games,
                (a, b) -> Long.compare(
                        b.lastPlayed,
                        a.lastPlayed
                )
        );
    }

    private synchronized void load() {

        games.clear();

        String raw = prefs.getString(KEY_LIBRARY, "[]");

        try {

            JSONArray array = new JSONArray(raw);

            for (int i = 0; i < array.length(); i++) {

                try {

                    JSONObject object = array.getJSONObject(i);

                    Game game = new Game(object);

                    if (game.exePath != null &&
                            !game.exePath.isEmpty()) {

                        games.add(game);
                    }

                } catch (Exception ignored) {
                    // Ignora apenas o registro inválido.
                }
            }

        } catch (Exception ignored) {
            games.clear();
        }
    }

    private synchronized void save() {

        try {

            JSONArray array = new JSONArray();

            for (Game game : games) {
                array.put(game.toJson());
            }

            prefs.edit()
                    .putString(KEY_LIBRARY, array.toString())
                    .apply();

        } catch (Exception e) {
            android.util.Log.e(
                    "PocketX86",
                    "Erro salvando biblioteca",
                    e
            );
        }
    }

    public synchronized String describe() {

        int count = games.size();

        if (count == 0) {
            return "Biblioteca vazia. Adicione um EXE.";
        }

        return count +
                (count == 1
                        ? " jogo na biblioteca."
                        : " jogos na biblioteca.");
    }
}
