package com.nrda.pocketx86;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Gerencia a biblioteca local de jogos (persistida em SharedPreferences).
 * Estilo Game Hub: lista de jogos com configurações individuais.
 */
public class GameManager {

    private static final String PREFS = "pocketx86_games";
    private static final String KEY_LIBRARY = "library";

    private final SharedPreferences prefs;
    private final List<Game> games = new ArrayList<>();

    public GameManager(Context context) {
        prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        load();
    }

    public synchronized List<Game> getGames() {
        return Collections.unmodifiableList(new ArrayList<>(games));
    }

    public synchronized Game findById(String id) {
        for (Game g : games) {
            if (g.id.equals(id)) return g;
        }
        return null;
    }

    public synchronized void add(Game game) {
        // Evita duplicar o mesmo EXE
        for (Game g : games) {
            if (g.exePath.equals(game.exePath)) {
                g.name = game.name;
                save();
                return;
            }
        }
        games.add(game);
        save();
    }

    public synchronized void update(Game game) {
        for (int i = 0; i < games.size(); i++) {
            if (games.get(i).id.equals(game.id)) {
                games.set(i, game);
                save();
                return;
            }
        }
    }

    public synchronized void remove(String id) {
        for (int i = 0; i < games.size(); i++) {
            if (games.get(i).id.equals(id)) {
                games.remove(i);
                save();
                return;
            }
        }
    }

    public synchronized void markPlayed(String id) {
        Game g = findById(id);
        if (g != null) {
            g.lastPlayed = System.currentTimeMillis();
            save();
        }
    }

    public synchronized void sortByLastPlayed() {
        Collections.sort(games, new Comparator<Game>() {
            @Override
            public int compare(Game a, Game b) {
                return Long.compare(b.lastPlayed, a.lastPlayed);
            }
        });
    }

    private void load() {
        games.clear();
        String raw = prefs.getString(KEY_LIBRARY, "[]");
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                games.add(new Game(o));
            }
        } catch (Exception ignored) {
            // biblioteca corrompida → começa vazia
        }
    }

    private void save() {
        try {
            JSONArray arr = new JSONArray();
            for (Game g : games) {
                arr.put(g.toJson());
            }
            prefs.edit().putString(KEY_LIBRARY, arr.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    public String describe() {
        int n = games.size();
        if (n == 0) return "Biblioteca vazia. Adicione um EXE.";
        return n + (n == 1 ? " jogo na biblioteca." : " jogos na biblioteca.");
    }
}
