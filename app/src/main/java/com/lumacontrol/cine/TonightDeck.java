package com.lumacontrol.cine;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Ephemeral choices. Never writes ratings, watch history or list membership. */
final class TonightDeck {
    private final List<JSONObject> queue = new ArrayList<>();
    final Set<String> skipped = new LinkedHashSet<>(), shown = new LinkedHashSet<>();
    private JSONObject undo;
    boolean chosen;

    void replace(List<JSONObject> options) {
        queue.clear();
        queue.addAll(options);
        undo = null;
        chosen = false;
    }

    List<JSONObject> visible() {
        List<JSONObject> page = new ArrayList<>(queue.subList(0, Math.min(queue.size(), chosen ? 1 : 3)));
        for (JSONObject it : page) shown.add(Store.key(it));
        return page;
    }

    void promote(JSONObject it) {
        int at = queue.indexOf(it);
        if (at > 0 && at < 3) Collections.swap(queue, 0, at);
    }

    void remove(boolean justTonight) {
        if (queue.isEmpty()) return;
        JSONObject first = queue.remove(0);
        undo = justTonight ? first : null;
        if (justTonight) skipped.add(Store.key(first));
    }

    boolean canUndo() { return undo != null; }

    void undo() {
        if (undo == null) return;
        skipped.remove(Store.key(undo));
        queue.add(0, undo);
        undo = null;
    }

    boolean pruneSeen() {
        if (undo != null && Ui.seen(undo)) undo = null;
        if (!queue.isEmpty() && Ui.seen(queue.get(0))) chosen = false;
        return queue.removeIf(Ui::seen);
    }

    // The account provides two separate newest-first runs. Preserve that grouping,
    // and keep imports with no known save order at the end.
    static List<JSONObject> oldestFirst(List<JSONObject> items, Set<String> ordered) {
        List<JSONObject> movies = new ArrayList<>(), tv = new ArrayList<>(), other = new ArrayList<>();
        for (JSONObject it : items) {
            if (!ordered.contains(Store.key(it))) other.add(it);
            else (Pick.tv(it) ? tv : movies).add(it);
        }
        Collections.reverse(movies);
        Collections.reverse(tv);
        movies.addAll(tv);
        movies.addAll(other);
        return movies;
    }

    static boolean watchSource(JSONObject it) {
        JSONArray a = it.optJSONArray("lists");
        return a != null && "w".equals(a.optString(0));
    }

    /** Keep taste ranking, alternating a saved title, a discovery and an earlier pending title. */
    static List<JSONObject> mix(List<JSONObject> ranked, List<JSONObject> saved, Set<String> pending) {
        List<JSONObject> mine = new ArrayList<>(), fresh = new ArrayList<>(), old = new ArrayList<>();
        Set<String> known = new LinkedHashSet<>(), eligible = new LinkedHashSet<>();
        for (JSONObject it : ranked) {
            eligible.add(Store.key(it));
            (pending.contains(Store.key(it)) ? mine : fresh).add(it);
        }
        for (JSONObject it : saved) if (watchSource(it) && eligible.contains(Store.key(it))) {
            old.add(it);
            known.add(Store.key(it));
        }
        List<JSONObject> early = oldestFirst(old, known);
        List<JSONObject> result = new ArrayList<>();
        Set<String> used = new LinkedHashSet<>();
        for (int i = 0; i < Math.max(mine.size(), fresh.size()); i++) {
            for (List<JSONObject> group : java.util.Arrays.asList(mine, fresh, early))
                if (i < group.size() && used.add(Store.key(group.get(i)))) result.add(group.get(i));
        }
        return result;
    }
}
