package com.lumacontrol.cine;

import static org.junit.Assert.*;
import java.util.Arrays;
import org.junit.Test;

/** Runs on every build (CI): the small parsers that are easy to break. */
public class ParseTest {
    @Test public void csvSplitHandlesQuotesAndCommas() {
        assertEquals(Arrays.asList("2024-01-01", "Kill Bill: Vol. 1", "2003", "4.5"), ImportActivity.split("2024-01-01,Kill Bill: Vol. 1,2003,4.5"));
        assertEquals(Arrays.asList("tt1", "Crouching Tiger, Hidden Dragon", "8"), ImportActivity.split("tt1,\"Crouching Tiger, Hidden Dragon\",8"));
        assertEquals(Arrays.asList("a \"b\"", ""), ImportActivity.split("\"a \"\"b\"\"\","));
    }

    @Test public void letterboxdAndImdbUseDifferentScalesAndDates() throws Exception {
        HistoryCsv diary = HistoryCsv.read(new java.io.StringReader("\uFEFFDate,Name,Year,Rating,Watched Date,Tags\r\n"
                + "2023-12-31,\"Dune\",1984,4.5,2021-10-11,\"test,\nfilm\"\n"
                + "2023-01-02,Dune,2021,5,,\n"), false);
        assertEquals(2, diary.entries.size());
        assertEquals(9, diary.entries.get(0).score, 0);
        assertEquals("2021-10-11", diary.entries.get(0).watched);
        assertEquals("", diary.entries.get(1).watched);
        String imdb = "Const,Title,Year,Your Rating,Date Rated\ntt0087182,Dune,1984,8,2021-10-16\n";
        HistoryCsv.Entry row = HistoryCsv.read(new java.io.StringReader(imdb), false).entries.get(0);
        assertEquals(8, row.score, 0);
        assertEquals("tt0087182", row.imdb);
        assertEquals("", row.watched);
        assertEquals(0, HistoryCsv.read(new java.io.StringReader(imdb), true).entries.get(0).score, 0);
    }

    @Test public void malformedHistoryIsNotSilentlyImported() throws Exception {
        HistoryCsv rows = HistoryCsv.read(new java.io.StringReader("Const,Title,Year,Your Rating\n"
                + "tt1111111,Dune,1984,15\ntt1,Dune,1984,7\ntt1111111,Dune,1984,NaN\n"), false);
        assertEquals(3, rows.skipped);
        assertTrue(rows.entries.isEmpty());
        for (String s : new String[]{"", "my,data\nmore,data", "Name,Year\n\"bad quote,1999"}) {
            assertThrows(java.io.IOException.class, () -> HistoryCsv.read(new java.io.StringReader(s), false));
        }
    }

    @Test public void ambiguousTitlesAndWrongRemakesAreNotGuessed() throws Exception {
        HistoryCsv.Entry row = HistoryCsv.read(new java.io.StringReader("Name,Year\nDune,1984\n"), false).entries.get(0);
        org.json.JSONArray movies = new org.json.JSONArray("[{id:438631,title:'Dune',release_date:'2021-01-01'}]");
        assertNull(HistoryCsv.match(row, movies));
        movies.put(new org.json.JSONObject("{id:841,title:'Duna',original_title:'Dune',release_date:'1984-01-01'}"));
        assertEquals(841, HistoryCsv.match(row, movies).getInt("id"));
        movies.put(new org.json.JSONObject("{id:999,title:'Dune',release_date:'1984-12-01'}"));
        assertNull(HistoryCsv.match(row, movies));
    }

    @Test public void listNameDropsPendingPrefix() {
        assertEquals("WWII", ListActivity.niceName("Por ver - WWII"));
        assertEquals("Navidad", ListActivity.niceName("por ver: Navidad"));
        assertEquals("Harry Potter", ListActivity.niceName("Harry Potter"));
    }

    @Test public void everythingAPersonDid() throws Exception {
        org.json.JSONObject cc = new org.json.JSONObject("{'cast':["
                + "{'media_type':'movie','id':1,'title':'Gran Torino','character':'Walt Kowalski','vote_count':900,'genre_ids':[18]},"
                + "{'media_type':'movie','id':2,'title':'Dirty Harry','character':'Harry Callahan (uncredited)','vote_count':1000,'genre_ids':[28]},"
                + "{'media_type':'movie','id':3,'title':'Un documental','character':'Self','vote_count':5,'genre_ids':[99]},"
                + "{'media_type':'movie','id':4,'title':'Viejo material','character':'Self (archive footage)','vote_count':9,'genre_ids':[99]},"
                + "{'media_type':'tv','id':5,'name':'Late Night','character':'Self - Guest','vote_count':70,'genre_ids':[10767]},"
                + "{'media_type':'tv','id':1,'name':'Rawhide','character':'Rowdy Yates','vote_count':60,'genre_ids':[37]}],"
                + "'crew':[{'media_type':'movie','id':1,'title':'Gran Torino','job':'Producer','vote_count':900,'genre_ids':[18]},"
                + "{'media_type':'movie','id':1,'title':'Gran Torino','job':'Director','vote_count':900,'genre_ids':[18]},"
                + "{'media_type':'movie','id':6,'title':'Bird','job':'Director','vote_count':300,'genre_ids':[18]},"
                + "{'media_type':'movie','id':7,'title':'Otra','job':'Thanks','vote_count':300,'genre_ids':[18]}]}");
        java.util.List<org.json.JSONObject> l = People.credits(cc);
        StringBuilder b = new StringBuilder();
        for (org.json.JSONObject x : l) b.append(x.optString("title")).append('=').append(x.optString("role")).append(';');
        assertEquals("Dirty Harry=Como Harry Callahan;Gran Torino=Dirección · Como Walt Kowalski · Producción;Bird=Dirección;Rawhide=Como Rowdy Yates;Un documental=Aparece en persona;", b.toString());
        assertEquals(3, People.did(l, "a"));
        assertEquals(2, People.did(l, "d"));
        assertEquals(2, People.did(l, "o"));
        assertEquals(0, People.credits(null).size());
    }

    @Test public void picturesOnTop() throws Exception {
        assertEquals(Arrays.asList("/b", "/a", "/c"), Slides.order("/b", Arrays.asList("/a", "/b", "/c")));
        assertEquals(Slides.MAX, Slides.order("/x", Arrays.asList("1", "2", "3", "4", "5", "6", "7", "8", "9")).size());
        assertEquals(0, Slides.order("", new java.util.ArrayList<>()).size());
        assertEquals(Arrays.asList("/1"), MainActivity.clean(new org.json.JSONObject("{'backdrops':[{'file_path':'/1','iso_639_1':null},{'file_path':'/2','iso_639_1':'en'}]}")));
    }

    @Test public void latinDetectsHangul() {
        assertEquals(true, Tmdb.latin("Bong Joon-ho"));
        assertEquals(false, Tmdb.latin("나홍진"));
    }

    @Test public void starsGoHalfByHalf() {
        assertEquals(0.5, RateSheet.at(0, 1000), 0);
        assertEquals(8.5, RateSheet.at(840, 1000), 0);
        assertEquals(10, RateSheet.at(1200, 1000), 0);
        assertEquals("8.5", RateSheet.num(8.5));
        assertEquals("8", RateSheet.num(8));
    }

    @Test public void reminderDays() {
        java.time.LocalTime six = java.time.LocalTime.of(18, 0);
        java.time.LocalDate fri = java.time.LocalDate.of(2026, 12, 18);
        assertEquals(fri.plusDays(1), Remind.weekend(fri.atTime(10, 0), six));
        assertEquals(fri.plusDays(1), Remind.weekend(fri.plusDays(1).atTime(10, 0), six));
        assertEquals(fri.plusDays(2), Remind.weekend(fri.plusDays(1).atTime(20, 0), six));
        assertEquals(fri.plusDays(8), Remind.weekend(fri.plusDays(2).atTime(20, 0), six));
        assertEquals(fri.atTime(18, 0), Remind.when(fri, six, fri.atTime(9, 0)));
        assertEquals(fri.atTime(21, 15), Remind.when(fri, six, fri.atTime(20, 15)));
        assertEquals("6:00 p. m.", Remind.hour(six));
        assertEquals("12:05 a. m.", Remind.hour(java.time.LocalTime.of(0, 5)));
    }

    @Test public void todayFitsYourTime() {
        assertTrue(TodayActivity.fits(90, 90));
        assertFalse(TodayActivity.fits(91, 90));
        assertFalse(TodayActivity.fits(94, 90));
        assertEquals(false, TodayActivity.fits(130, 120));
        assertEquals(false, TodayActivity.fits(0, 90));
        assertEquals(true, TodayActivity.fits(0, 0));
    }

    @Test public void joinedSectionsKeepPlaceAndVisibility() {
        assertEquals("top,bestmv,newplat,box", HomeActivity.merged("top,docs,newtv,besttv,newplat,bestmv,box", "besttv,bestmv", HomeActivity.NEW, HomeActivity.BEST)[0]);
        assertEquals("", HomeActivity.merged("top,docs", "besttv,bestmv", HomeActivity.NEW, HomeActivity.BEST)[1]);
        assertEquals("newplat", HomeActivity.merged("", "newplat,newtv", HomeActivity.NEW, HomeActivity.BEST)[1]);
        assertEquals("ask,top,box", HomeActivity.merged("ask,soon,top,box", "top", HomeActivity.SOON)[0]);
        assertEquals("", HomeActivity.merged("ask,soon,top,box", "top", HomeActivity.SOON)[1]);
    }

    @Test public void jobsOfOnePersonTogether() {
        assertEquals("Dirección", Pick.and(Arrays.asList("Dirección")));
        assertEquals("Dirección y guion", Pick.and(Arrays.asList("Dirección", "Guion", "Guion")));
        assertEquals("Dirección, guion y montaje", Pick.and(Arrays.asList("Dirección", "Guion", "Montaje")));
    }

    @Test public void decimalsWithAPoint() {
        assertEquals("8.5", Ui.num(8.5));
        assertEquals("10", Ui.num(10));
        assertEquals("Amazon Prime Video", Plat.clean("Amazon Prime Video with Ads"));
        assertEquals("Netflix", Plat.clean("Netflix Standard with Ads"));
    }

    @Test public void tasteNeedsSeveralTitles() {
        assertEquals(0.5, Taste.weight(3, 1), 0.001);
        assertEquals(true, Taste.weight(20, 20) > Taste.weight(2, 2));
    }

    @Test public void mixedRowTakesTurns() {
        assertEquals(Arrays.asList("p1", "s1", "d1", "p2", "p3"), HomeActivity.mix(Arrays.asList(Arrays.asList("p1", "p2", "p3"), Arrays.asList("s1"), Arrays.asList("d1", "p1"))));
    }

    @Test public void noticesOfPeopleYouFollow() {
        java.time.LocalDate t = java.time.LocalDate.of(2026, 12, 20), since = t.minusDays(5);
        assertEquals(true, People.fresh(t, since, t));
        assertEquals(true, People.fresh(t.minusDays(3), since, t));
        assertEquals(false, People.fresh(t.minusDays(6), since, t));
        assertEquals(false, People.fresh(t.plusDays(2), since, t));
        assertEquals(false, People.counts("Self - Guest", Arrays.asList()));
        assertEquals(false, People.counts("Host", Arrays.asList(10767)));
        assertEquals(true, People.counts("Chani", Arrays.asList(878)));
        assertEquals(true, People.counts("Selfridge", Arrays.asList(18)));
    }

    @Test public void draggingARow() {
        assertEquals(2, DragRows.slot(2, 20, 54, 5));
        assertEquals(3, DragRows.slot(2, 40, 54, 5));
        assertEquals(0, DragRows.slot(2, -900, 54, 5));
        assertEquals(4, DragRows.slot(2, 900, 54, 5));
    }

    @Test public void recommendationsWeigh() {
        assertEquals(1, Tmdb.pull(10), 0.001);
        assertEquals(0, Tmdb.pull(5), 0.001);
        assertEquals(true, Tmdb.pull(9) > Tmdb.pull(7) && Tmdb.pull(7) > Tmdb.pull(0));
        assertEquals(true, Tmdb.theme("world war ii"));
        assertEquals(false, Tmdb.theme("based on novel or book"));
        assertEquals(false, Tmdb.theme("duringcreditsstinger"));
    }

    @Test public void filmsOnAtTheCinema() {
        String h = "<article data-testid=\"multiplex-film-row\" class=\"x\"><h2 class=\"a\"><a href=\"/peliculas/HO1\" class=\"c\">Dune: Parte 3</a></h2><div class=\"m\"><p class=\"t\">Dune: Part Three</p></div><dt>Estreno:</dt><dd>16 de diciembre de 2026</dd><dt>Duración:</dt><dd>2h 46m</dd></article>"
                + "<article data-testid=\"multiplex-film-row\"><h2><a>D&#x27;Artagnan</a></h2><div><span>Todos</span></div></article>";
        java.util.List<String[]> l = Cartelera.parse(h);
        assertEquals(2, l.size());
        assertEquals("Dune: Parte 3|Dune: Part Three|2026-12-16|2h 46m|/peliculas/HO1", String.join("|", l.get(0)));
        assertEquals("D'Artagnan||||", String.join("|", l.get(1)));
    }

    @Test public void wednesdaysAtNineAndTwelve() {
        java.time.LocalDateTime wed = java.time.LocalDateTime.of(2026, 12, 23, 8, 0);
        assertEquals(wed.withHour(9), Cartelera.next(wed.minusDays(2)));
        assertEquals(wed.withHour(9), Cartelera.next(wed));
        assertEquals(wed.withHour(12), Cartelera.next(wed.withHour(9)));
        assertEquals(wed.withHour(9).plusDays(7), Cartelera.next(wed.withHour(12)));
    }

    @Test public void findsAnOptionHoweverItIsTyped() {
        org.junit.Assert.assertTrue(LibraryActivity.score("pais", "País", "region") > 0);
        org.junit.Assert.assertTrue(LibraryActivity.score("netflix", "Mis plataformas", "netflix max") > 0);
        org.junit.Assert.assertTrue(LibraryActivity.score("que veo", "¿Qué veo hoy?", "") > 0);
        org.junit.Assert.assertTrue(LibraryActivity.score("widget", "Widgets", "") > LibraryActivity.score("widget", "Para esta noche", "widget"));
        assertEquals(0, LibraryActivity.score("widget xyz", "Widgets", ""));
        assertEquals(0, LibraryActivity.score("  ", "Widgets", ""));
    }

    @Test public void studiosHoweverTheyAreTyped() {
        assertEquals("pixar", Studio.clean("Películas de Pixar"));
        assertEquals("ghibli", Studio.clean("Studio Ghibli"));
        assertEquals("marvel", Studio.clean("Marvel Studios"));
        org.junit.Assert.assertTrue(Studio.known("DISNEY"));
        org.junit.Assert.assertFalse(Studio.known("dune"));
        org.junit.Assert.assertTrue(Studio.same("Walt Disney Animation Studios", "disney"));
        org.junit.Assert.assertTrue(Studio.same("Cartoon Saloon", "cartoon saloon"));
        org.junit.Assert.assertFalse(Studio.same("Dune Entertainment Partners", "dune"));
    }

    private static org.json.JSONObject album(String name, String artist, String year) throws Exception {
        return new org.json.JSONObject().put("collectionName", name).put("artistName", artist).put("releaseDate", year + "-01-01").put("trackCount", 12).put("primaryGenreName", "Soundtrack");
    }

    @Test public void theRightSoundtrack() throws Exception {
        org.junit.Assert.assertTrue(Music.score(album("The Godfather (Soundtrack from the Motion Picture)", "Nino Rota", "1991"), "The Godfather", "Nino Rota", "1972", false) > 0);
        assertEquals(0, Music.score(album("The Godfather, Pt. II (Original Soundtrack)", "Somebody", "1974"), "The Godfather", "Nino Rota", "1972", false));
        assertEquals(0, Music.score(album("Dune: Part Two (Original Motion Picture Soundtrack)", "Hans Zimmer", "2024"), "Dune", "Hans Zimmer", "2021", false));
        assertEquals(0, Music.score(album("Up All Night Soundtrack", "One Direction", "2009"), "Up", "Michael Giacchino", "2015", false));
    }

    @Test public void sagasWithoutTheWordCollection() {
        assertEquals("El padrino", Pop.saga("El padrino - Colección"));
        assertEquals("Harry Potter", Pop.saga("Harry Potter Collection"));
        assertEquals("Harry Potter", Pop.saga("Harry Potter - Colección"));
    }

    @Test public void settingsHelpers() {
        assertTrue(SettingsActivity.refused("HTTP 401: Invalid API key!"));
        assertFalse(SettingsActivity.refused("Unable to resolve host"));
        assertEquals("Coral", SettingsActivity.voiceName("coral"));
        assertEquals("7 o más", WidgetSettingsActivity.name(WidgetSettingsActivity.VOTE, "7"));
        assertTrue(Backup.due(0, Backup.WEEK));
        assertFalse(Backup.due(1000, 2000));
        assertTrue("the keys never go in a copy", Backup.SECRET.containsAll(java.util.Arrays.asList("tmdb", "tmdb4", "gemini", "openai", "omdb", "rapid", "session", "v4access")));
    }

    @Test public void yearInNumbers() throws Exception {
        java.util.List<org.json.JSONObject> seen = new java.util.ArrayList<>(), rated = new java.util.ArrayList<>();
        seen.add(new org.json.JSONObject().put("key", "movie:1").put("type", "movie").put("date", "2026-03-02").put("runtime", 120).put("score", 7).put("director", "A, B"));
        seen.add(new org.json.JSONObject().put("key", "tv:2").put("type", "tv").put("date", "2025-03-02"));
        rated.add(new org.json.JSONObject().put("key", "movie:3").put("type", "movie").put("date", "2026-05-02").put("score", 9));
        DiaryActivity.Stats s = DiaryActivity.compute(new java.util.ArrayList<>(seen), rated, 2026, false);
        assertEquals(2, s.all);
        assertEquals(120, s.minutes);
        assertEquals(1, s.months[2]);
        assertEquals("movie:3", s.best.get(0).optString("key"));
        assertEquals(3, DiaryActivity.compute(new java.util.ArrayList<>(seen), rated, 2026, true).all);
        assertEquals("1 película y 2 series", YearActivity.count(1, 2));
    }

    @Test public void listsWorthShowing() throws Exception {
        java.util.List<org.json.JSONObject> l = new java.util.ArrayList<>();
        for (String[] x : new String[][]{{"1", "Movies I watched", "300"}, {"2", "Best of the 90s", "90"}, {"3", "Best of the 90s!", "50"}, {"4", "Oscar winners", "3"}, {"5", "Christmas", "40"}})
            l.add(new org.json.JSONObject().put("id", x[0]).put("name", x[1]).put("count", Integer.parseInt(x[2])).put("hits", 1));
        assertEquals(2, Pop.rank(new java.util.ArrayList<>(l), "").size());
        assertEquals("5", Pop.rank(new java.util.ArrayList<>(l), "navidad").get(0).optString("id"));
        assertEquals("time travel", Pop.english("viajes en el tiempo"));
    }

    @Test public void invitationsContainNoCredentials() {
        String message = Invite.message();
        assertFalse(message.contains("LUMACINE:"));
        assertFalse(message.matches("(?s).*[A-Za-z0-9_-]{32,}.*"));
        assertTrue(message.contains("TMDB"));
    }

    @Test public void cinemasOfEveryCity() {
        assertEquals("medellin/vizcaya", Cartelera.whole("vizcaya"));
        assertEquals("cali/unicali", Cartelera.whole("cali/unicali"));
        assertEquals("", Cartelera.whole(""));
        assertEquals("Vizcaya", Cartelera.name("medellin/vizcaya"));
        assertEquals("", Cartelera.name("no/hay"));
        assertEquals("bogota", Cartelera.city("bogota/andino"));
        java.util.Set<String> s = new java.util.HashSet<>();
        for (String[] x : Cartelera.CINES) { assertTrue(x[0], s.add(x[0])); assertTrue(x[0], x[0].matches("[a-z]+/[a-z0-9-]+")); }
    }

    @Test public void theAiAnswersInManyWays() {
        assertEquals("{\"a\":1}", Narrator.only("```json\n{\"a\":1}\n```"));
        assertEquals("nada", Narrator.only("nada"));
        assertTrue(Narrator.badKey("HTTP 400: [{\"error\":{\"message\":\"API key not valid\"}}]"));
        assertTrue(Narrator.badKey("HTTP 401: "));
        assertFalse(Narrator.badKey("HTTP 400: reasoning_effort"));
        assertFalse(Narrator.badKey("HTTP 429: limit"));
    }

    @Test public void whatYouSaidFadesAsYouScore() {
        assertEquals(1, Taste.fade(0), 0);
        assertEquals(0.5, Taste.fade(20), 0);
        assertEquals(0, Taste.fade(300), 0);
    }

    private static int fits(String title, String typed) { return Suggest.tier(Suggest.plain(title), Suggest.plain(typed)); }

    @Test public void suggestsWhileYouType() {
        assertEquals(6, fits("Dune", "dune")); assertEquals("the article doesn't count", 6, fits("The Batman", "batman"));
        assertEquals(5, fits("Spider-Man: No Way Home", "spider m")); assertEquals("with or without the hyphen", 4, fits("Spider-Man: No Way Home", "spiderman"));
        assertEquals(4, fits("El señor de los anillos", "anil")); assertEquals("in any order", 3, fits("Harry Potter y la piedra filosofal", "piedra harry"));
        assertEquals("a swapped letter", 1, fits("Interstellar", "intersetllar")); assertEquals("a missing one", 1, fits("Oppenheimer", "openheimer"));
        assertEquals(0, fits("Dune", "matrix")); assertEquals("", Suggest.plain("¿?"));
    }
    @Test public void theKnownOneBeatsTheExactOne() {
        assertTrue(Suggest.score(5, 100) > Suggest.score(6, 1)); assertTrue(Suggest.score(6, 60) > Suggest.score(5, 100)); assertTrue("fame alone isn't enough", Suggest.score(5, 1) > Suggest.score(0, 900));
    }
    @Test public void oldCardStylesBecomePosters() {
        assertEquals(0, ListActivity.styleAt(1)); assertEquals(0, ListActivity.styleAt(2)); assertEquals("Con detalles", ListActivity.STYLES[ListActivity.styleAt(3)]); assertEquals("Escenas", ListActivity.STYLES[ListActivity.styleAt(4)]);
    }
    @Test public void theSpringPassesAndStops() {
        Fx.Spring s = new Fx.Spring(0, .002f, () -> { }); s.goal = 1; float top = 0; int n = 0;
        while (!s.step(.016f) && n++ < 400) top = Math.max(top, s.pos);
        assertTrue("goes past it", top > 1.05f && top < 1.6f); assertEquals(1, s.pos, 0); assertTrue("under a second and a half", n < 95);
    }
    @Test public void aPersonsWorkInRows() throws Exception {
        java.util.List<org.json.JSONObject> l = People.credits(new org.json.JSONObject("{cast:[{id:1,media_type:movie,title:A,character:Bob,vote_count:5}],crew:["
                + "{id:1,media_type:movie,title:A,job:Producer},{id:2,media_type:movie,title:B,job:Editor},{id:3,media_type:movie,title:C,job:Editor},{id:4,media_type:movie,title:D,job:Grip}]}"));
        StringBuilder b = new StringBuilder();
        for (String[] w : People.kinds(l, "Acting")) b.append(w[0]);
        assertEquals("known for first, then the most, the rest last", "aepx", b.toString());
        assertEquals("Novato, California, Estados Unidos", People.place("Novato, California, USA")); assertEquals("Montaje", People.dept("Editing")); assertEquals("Westminster, Londres, Inglaterra, Reino Unido", People.place("Westminster, London, England, UK"));
    }
    @Test public void paces() {
        assertNull(Pace.of("")); assertArrayEquals(new long[]{300, 300, 1}, Pace.of("300")); assertArrayEquals(new long[]{20, 900, 4}, Pace.of("900,10,20,30"));
        assertEquals("3,4", Pace.last("1,2,3,4", 2)); assertEquals("240 ms", Pace.say(240)); assertEquals("1.3 s", Pace.say(1260));
    }
    @Test public void aFamousSurname() throws Exception {
        java.util.List<org.json.JSONObject> l = new java.util.ArrayList<>();
        l.add(new org.json.JSONObject("{type:movie,title:'Nolan the Samurai',votes:3}")); l.add(new org.json.JSONObject("{type:person,title:'Christopher Nolan',votes:39000}"));
        assertTrue(Suggest.surname(l, "nolan")); l.add(new org.json.JSONObject("{type:movie,title:'Nolan',votes:900}")); assertFalse(Suggest.surname(l, "nolan"));
        assertFalse("the start of a word isn't a surname", Suggest.surname(l, "nola"));
    }
    @Test public void greyInTurns() { assertFalse(Bands.grey(0, 1)); assertTrue(Bands.grey(1, 1)); assertFalse(Bands.grey(2, 1)); assertTrue(Bands.grey(0, 0)); }

    @Test public void newBackupsMatchTheSignedInAccountAndNeverReplaceSessions() throws Exception {
        org.json.JSONObject f = new org.json.JSONObject().put("app", "luma-cine");
        assertTrue(Backup.accepts(f, "17"));
        assertFalse(Backup.accepts(f, ""));
        f.put("backupProfile", "tmdb-17");
        assertTrue(Backup.accepts(f, "17"));
        assertFalse(Backup.accepts(f, "18"));
        assertFalse(Backup.accepts(f.put("app", "other"), "17"));
        assertTrue(Backup.portable("diary"));
        for (String key : Arrays.asList("session", "account", "user", "tmdb", "cache_watch", "backupProfile", "auto_dir", "v4access"))
            assertFalse(Backup.portable(key));
    }
}
