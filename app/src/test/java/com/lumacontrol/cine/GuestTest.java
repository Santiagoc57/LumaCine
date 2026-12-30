package com.lumacontrol.cine;

import org.junit.After;
import org.junit.Test;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.json.JSONObject;
import static org.junit.Assert.*;

public class GuestTest {
    private final boolean language = L.en;
    @After public void restore() { L.en = language; }

    @Test public void localShelfIsIndependentOfPrivateSearchCache() throws Exception {
        Suggest.reset();
        try {
            Suggest.ALL.put("movie:1", new Suggest.Known(new JSONObject().put("title","Personal only").put("id",1)));
            assertTrue(GuestCatalog.local("Personal only").isEmpty());
            Set<Integer> ids = new HashSet<>();
            for (JSONObject film : GuestCatalog.local("")) {
                assertTrue(ids.add(film.getInt("id")));
                assertTrue(film.getInt("duration") > 0);
                assertFalse(film.getString("overview").isEmpty());
                assertFalse(film.has("session"));
            }
            assertEquals(16, ids.size());
        } finally { Suggest.reset(); }
    }

    @Test public void remakesTranslationsAndDirectorAreSearchable() {
        L.en = false;
        assertEquals(2, GuestCatalog.local("Dune").size());
        assertEquals(841, GuestCatalog.local("Duna (1984)").get(0).optInt("id"));
        assertEquals(438631, GuestCatalog.local("Dune 2021").get(0).optInt("id"));
        assertTrue(GuestCatalog.local("Dune 2010").isEmpty());
        assertEquals(3, GuestCatalog.local("Nolan").size());
        assertEquals("Parásitos", GuestCatalog.local("parasitos").get(0).optString("title"));
        L.en = true;
        assertEquals("The Godfather", GuestCatalog.local("El padrino").get(0).optString("title"));
        assertTrue(GuestCatalog.local("No such movie on this shelf").isEmpty());
    }

    @Test public void signInHandoffDoesNotCarryCredentialsOrAccountData() throws Exception {
        JSONObject movie = GuestCatalog.local("Dune 1984").get(0).put("session", "test").put("mine", 8).put("lists", "personal");
        JSONObject pending = GuestCatalog.pending(movie);
        assertEquals(841, pending.getInt("id"));
        assertFalse(pending.has("session"));
        assertFalse(pending.has("mine"));
        assertFalse(pending.has("lists"));
        assertThrows(org.json.JSONException.class, () -> GuestCatalog.pending(new JSONObject()));
    }

    @Test public void routedRequestsContainNoAppKeyAndPreserveFilters() {
        String routed = Tmdb.route("/search/movie?query=Dune&primary_release_year=1984", "", "es-ES");
        assertEquals("luma-catalog:/search/movie?query=Dune&primary_release_year=1984&language=es-ES", routed);
        assertFalse(routed.contains("api_key"));
        assertEquals("https://api.themoviedb.org/3/movie/841?api_key=local&language=en-US",
                Tmdb.route("/movie/841", "local", "en-US"));
    }

    @Test public void guestRequestsOnlySendMovieFilters() throws Exception {
        L.en = false;
        JSONObject body = GuestCatalog.searchBody(new Suggest.Query("Duna (1984)"), 2);
        assertEquals("search", body.getString("action"));
        assertEquals("es-ES", body.getString("language"));
        assertEquals("Duna", body.getString("title"));
        assertEquals(1984, body.getInt("year"));
        assertEquals(2, body.getInt("page"));
        assertEquals(5, body.length());
        L.en = true;
        JSONObject trending = GuestCatalog.searchBody(new Suggest.Query("  "), 1);
        assertEquals("trending", trending.getString("action"));
        assertEquals("en-US", trending.getString("language"));
        assertEquals(3, trending.length());
    }

    @Test public void guestPagesFilterDuplicatesAndMismatchedYears() throws Exception {
        JSONObject result = new JSONObject("{total_pages:700,results:[{title:'Dune',release_date:'1984-12-01',id:841},"
                + "{id:841,title:'Duna'},{id:23,adult:true,title:'No'},{id:6,title:'Dune',release_date:'2021-10-01'}]}");
        assertEquals(2, GuestCatalog.parse(result, "").items.size());
        GuestCatalog.Page parsed = GuestCatalog.parse(result, "Dune 1984");
        assertEquals(500, parsed.total);
        assertEquals(1, parsed.items.size());
        assertEquals(841, parsed.items.get(0).getInt("id"));
    }
}
