package com.lumacontrol.cine;

import static org.junit.Assert.*;
import java.util.*;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

public class DiscoveryTest {
    private static JSONObject film(int id, String title, String year) throws Exception {
        return new JSONObject().put("id", id).put("title", title).put("year", year).put("type", "movie");
    }

    @Test public void remakesAndTranslatedTitlesUseTheSameYear() throws Exception {
        JSONObject old = film(1,"Duna","1984").put("orig","Dune"), recent = film(2,"Dune","2021").put("pop",9000);
        List<JSONObject> both = Arrays.asList(recent, old);
        assertEquals(Collections.singletonList(old), Suggest.sort(both, "Dune 1984"));
        assertEquals(Collections.singletonList(old), Suggest.sort(both, "Duna (1984)"));
        assertEquals(Collections.singletonList(recent), Suggest.sort(both, "Dune 2021"));
        assertTrue(Suggest.sort(both, "Dune 1995").isEmpty());
        assertEquals(2, Suggest.sort(both, "Dune").size());
    }

    @Test public void numericAndLiteralTitlesRemainSearchable() throws Exception {
        assertFalse(new Suggest.Query("1917").dated());
        assertFalse(new Suggest.Query("1984").dated());
        assertFalse(new Suggest.Query("2001: Una odisea del espacio").dated());
        JSONObject film = film(3,"Blade Runner 2049","2017");
        assertEquals(film, Suggest.sort(Collections.singletonList(film), "Blade Runner 2049").get(0));
        assertEquals("2049", new Suggest.Query("Blade Runner 2049").year);
        assertEquals("1984", new Suggest.Query("1984 (1984)").title);
    }

    @Test public void asksTheRightYearForEachKind() {
        Suggest.Query q = new Suggest.Query("Dune 1984");
        assertTrue(Tmdb.searchPath(q, "movie", false).endsWith("query=Dune&primary_release_year=1984"));
        assertTrue(Tmdb.searchPath(q, "tv", false).endsWith("query=Dune&first_air_date_year=1984"));
        assertFalse(Tmdb.searchPath(q, "movie", true).contains("release_year"));
    }

    @Test public void knownOriginalAndTypoDoNotRequireAPoster() throws Exception {
        Suggest.reset();
        try {
            JSONObject it = film(11, "Interestelar","2014").put("details",new JSONObject().put("original","Interstellar"));
            Suggest.add(Collections.singletonList(it));
            assertEquals(it, Suggest.now("Intersetllar 2014", 5).get(0));
            assertTrue(Suggest.now("Interstellar 1984", 5).isEmpty());
        } finally { Suggest.reset(); }
    }

    @Test public void usesLocalLanguageArtworkWithoutTrustingInvalidPaths() throws Exception {
        JSONArray logos = new JSONArray("[{width:880,height:270,iso_639_1:en,file_path:'/a.png',vote_average:10},{width:500,height:180,iso_639_1:es,file_path:'/b.png'},{width:800,height:300,iso_639_1:es,file_path:'//bad.png'}]");
        assertEquals("/b.png", Tmdb.titleArt(logos, "es"));
        assertEquals("/a.png", Tmdb.titleArt(logos, "en"));
        assertEquals("", Tmdb.titleArt(null, "es"));
        assertEquals("", Tmdb.titleArt(new JSONArray("[{width:800,height:250,file_path:'/test.svg'}]"), "es"));
    }

    @Test public void strictTimeAndSubscriptionAreJointRequirements() throws Exception {
        JSONObject it = film(1,"Alpha","1984"), d = new JSONObject("{cc:CO,runtime:90,providers:[{name:'Max'}]}");
        it.put("details",d);
        Tonight rules = new Tonight("mine",90,"CO",Collections.emptySet(), Collections.singleton("Max"),Collections.emptySet());
        assertTrue(rules.fits(it));
        assertFalse(Tmdb.freshOffers(it,"CO"));
        d.put("checkedAt", System.currentTimeMillis());
        assertTrue(Tmdb.freshOffers(it,"CO"));
        d.put("runtime",91);
        assertFalse(rules.fits(it));
        d.put("runtime",0);
        assertFalse(rules.fits(it));
        d.put("runtime",80).put("cc","ES");
        assertFalse(rules.fits(it));
        d.put("cc","CO").put("providers",new JSONArray());
        assertFalse(rules.fits(it));
    }

    @Test public void sourceGenreAndDiscardsAreHardLimits() throws Exception {
        JSONObject x = film(11,"Alpha","1984").put("genres",new JSONArray("[28]"));
        Tonight rules = new Tonight("mine",0,"CO",Collections.singleton(ListActivity.GNAME[0]),Collections.emptySet(), Collections.singleton("movie:12"));
        assertTrue(rules.candidate(x,true));
        assertFalse(rules.candidate(x,false));
        assertFalse(rules.candidate(x.put("id",12),true));
        assertFalse(rules.candidate(x.put("id",13).put("genres", new JSONArray("[18]")),true));
    }

    @Test public void modelMustIdentifyTheCorrectWork() throws Exception {
        JSONObject x = film(11,"El padrino","1972").put("orig","The Godfather");
        JSONObject guess = film(11,"The Godfather","1972");
        assertTrue(Tonight.sameTitle(x, guess));
        assertFalse(Tonight.sameTitle(x, guess.put("year","1990")));
        assertFalse(Tonight.sameTitle(x, guess.put("year","1972").put("type","tv")));
    }

    @Test public void oneUnrelatedMatchOrTheSameYearDoesNotJustifyARating() throws Exception {
        JSONObject it = film(11,"Alpha","1984");
        assertNull(Ratings.match(new JSONArray("[{title:Beta,year:2011}]"),it));
        assertNull(Ratings.match(new JSONArray("[{title:Beta,year:1984},{title:Alpha,year:2011}]"),it));
        assertNull(Ratings.match(new JSONArray("[{title:Alpha,year:1984,type:tv}]"),it));
        assertNull(Ratings.match(new JSONArray("[{title:Alpha,year:1984},{title:Alpha,year:1984}]"),it));
        assertNotNull(Ratings.match(new JSONArray("[{title:Alpha,year:1984}]"),it));
        assertEquals("https://www.themoviedb.org/movie/11",Ratings.tmdbUrl(it));
        assertEquals("https://www.themoviedb.org/tv/11",Ratings.tmdbUrl(it.put("type","tv")));
        assertFalse(Ratings.trusted(new JSONObject("{v:'8.2',src:rapid}")));
    }

    @Test public void zeroIsDifferentFromMissingAndNoVotes() throws Exception {
        JSONObject x = new JSONObject("{id:123,title:Alpha}");
        assertFalse(Tmdb.item("movie",x).has("tmdbVote"));
        x.put("vote_average",0).put("vote_count",0);
        assertFalse(Ratings.hasVote(Tmdb.item("movie",x)));
        assertTrue(Ratings.hasVote(Tmdb.item("movie",x.put("vote_count",5))));
    }

    @Test public void onlyTheLegacyOwnerReusesUnscopedData() {
        assertEquals("", Profiles.nameFor("12","12"));
        assertEquals("_19", Profiles.nameFor("19","12"));
        assertNotEquals(Profiles.GUEST,Profiles.nameFor("19",""));
        assertThrows(IllegalArgumentException.class, () -> Profiles.nameFor("../","12"));
    }
}
