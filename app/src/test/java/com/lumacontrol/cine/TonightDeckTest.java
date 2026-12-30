package com.lumacontrol.cine;

import static org.junit.Assert.*;
import java.util.*;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

public class TonightDeckTest {
    private JSONObject film(int n) throws Exception {
        return new JSONObject().put("id",n).put("type","movie").put("title","Test "+n)
                .put("year","1999").put("lists",new JSONArray().put("w"));
    }

    @Test public void chooseSkipAndUndoOnlyAffectTheSession() throws Exception {
        List<JSONObject> data=Arrays.asList(film(1),film(2),film(3),film(4));
        String initial=data.toString();
        TonightDeck deck=new TonightDeck();
        deck.replace(data);
        assertEquals(data.subList(0,3),deck.visible());
        deck.promote(data.get(2));
        deck.chosen=true;
        assertEquals(Collections.singletonList(data.get(2)),deck.visible());
        deck.chosen=false;
        deck.remove(true);
        assertEquals(Arrays.asList(data.get(1),data.get(0),data.get(3)),deck.visible());
        assertTrue(deck.skipped.contains("movie:3"));
        deck.undo();
        assertTrue(deck.skipped.isEmpty());
        assertEquals(data.get(2),deck.visible().get(0));
        deck.remove(true);
        deck.replace(Collections.singletonList(data.get(3)));
        assertTrue(deck.skipped.contains("movie:3"));
        assertFalse(deck.canUndo());
        assertTrue(new TonightDeck().skipped.isEmpty());
        assertEquals(initial,data.toString());
    }

    @Test public void olderOrderIsNotReleaseOrderAndOtherSourcesStayLast() throws Exception {
        JSONObject newest=film(1).put("year","1940"), earlier=film(2).put("year","2024");
        JSONObject tv=film(1).put("type","tv"), imported=film(3);
        List<JSONObject> items=Arrays.asList(newest,earlier,tv,imported);
        Set<String> known=new HashSet<>(Arrays.asList("movie:1","movie:2","tv:1"));
        assertEquals(Arrays.asList(earlier,newest,tv,imported),TonightDeck.oldestFirst(items,known));
        assertSame(newest,items.get(0));
    }

    @Test public void blendIncludesPendingDiscoveryAndOlderPendingWithoutRepeats() throws Exception {
        JSONObject a=film(1),b=film(2),c=film(3),d=film(4);
        Set<String> saved=new HashSet<>(Arrays.asList("movie:1","movie:2","movie:3"));
        List<JSONObject> mixed=TonightDeck.mix(Arrays.asList(a,b,c,d),Arrays.asList(a,b,c),saved);
        assertEquals(Arrays.asList(a,d,c,b),mixed);
        assertEquals(Collections.singletonList(d),TonightDeck.mix(Collections.singletonList(d),Arrays.asList(a,b,c),saved));
    }

    @Test public void oldCopyDoesNotRestoreDeletedMembershipOrOverwriteRating() throws Exception {
        GoogleShelf old=new GoogleShelf("other"), current=new GoogleShelf("phone");
        JSONObject m=film(1);
        old.change(m,GoogleShelf.WATCH,true);
        old.change(m,GoogleShelf.SCORE,9);
        old.change(m,GoogleShelf.FAV,true);
        current.change(m,GoogleShelf.WATCH,false);
        current.change(m,GoogleShelf.SCORE,7);
        GoogleShelf parsed=new GoogleShelf("new");
        parsed.merge(old.encode());
        assertEquals(1,current.copy().importMissing(parsed));
        assertFalse(current.flag(GoogleShelf.movie(m),GoogleShelf.FAV));
        assertEquals(1,current.importMissing(parsed));
        assertEquals(0,current.importMissing(parsed));
        assertFalse(current.flag(GoogleShelf.movie(m),GoogleShelf.WATCH));
        assertTrue(current.flag(GoogleShelf.movie(m),GoogleShelf.FAV));
        assertEquals(7,current.rating(GoogleShelf.movie(m)),0);
    }

    @Test public void googleCandidatesUseOnlyThisLibraryAndExactMovieIds() throws Exception {
        GoogleShelf a=new GoogleShelf("a"), b=new GoogleShelf("b");
        a.change(film(1),GoogleShelf.WATCH,true);
        a.change(film(2),GoogleShelf.SCORE,8);
        a.change(film(3),GoogleShelf.VIEW+"?",true);
        a.change(film(4).put("type","tv"),GoogleShelf.WATCH,true);
        b.change(film(5),GoogleShelf.WATCH,true);
        Map<String,JSONObject> watch=new LinkedHashMap<>();
        Set<String> seen=new HashSet<>();
        assertTrue(a.catalog(watch,seen));
        assertEquals(Collections.singleton("movie:1"),watch.keySet());
        assertEquals(new HashSet<>(Arrays.asList("movie:2","movie:3")),seen);
        assertFalse(Backup.portable("today_no_catalog_1234"));
        assertTrue(Backup.portable("today_time"));
    }
}
