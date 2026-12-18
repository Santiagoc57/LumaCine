package com.lumacontrol.cine;

import static org.junit.Assert.assertEquals;
import java.util.Arrays;
import org.junit.Test;

/** Runs on every build (CI): the small parsers that are easy to break. */
public class ParseTest {
    @Test public void csvSplitHandlesQuotesAndCommas() {
        assertEquals(Arrays.asList("2024-01-01", "Kill Bill: Vol. 1", "2003", "4.5"), ImportActivity.split("2024-01-01,Kill Bill: Vol. 1,2003,4.5"));
        assertEquals(Arrays.asList("tt1", "Crouching Tiger, Hidden Dragon", "8"), ImportActivity.split("tt1,\"Crouching Tiger, Hidden Dragon\",8"));
        assertEquals(Arrays.asList("a \"b\"", ""), ImportActivity.split("\"a \"\"b\"\"\","));
    }

    @Test public void listNameDropsPendingPrefix() {
        assertEquals("WWII", ListActivity.niceName("Por ver - WWII"));
        assertEquals("Navidad", ListActivity.niceName("por ver: Navidad"));
        assertEquals("Harry Potter", ListActivity.niceName("Harry Potter"));
    }

    @Test public void latinDetectsHangul() {
        assertEquals(true, Tmdb.latin("Bong Joon-ho"));
        assertEquals(false, Tmdb.latin("나홍진"));
    }
}
