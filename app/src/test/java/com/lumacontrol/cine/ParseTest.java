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

    @Test public void starsGoHalfByHalf() {
        assertEquals(0.5, RateSheet.at(0, 1000), 0);
        assertEquals(8.5, RateSheet.at(840, 1000), 0);
        assertEquals(10, RateSheet.at(1200, 1000), 0);
        assertEquals("¡Magnífica!", RateSheet.word(8.5));
        assertEquals("Sin calificar", RateSheet.word(0));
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
        assertEquals(true, TodayActivity.fits(94, 90));
        assertEquals(false, TodayActivity.fits(130, 120));
        assertEquals(false, TodayActivity.fits(0, 90));
        assertEquals(true, TodayActivity.fits(0, 0));
    }
}
