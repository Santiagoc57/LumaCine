package com.lumacontrol.cine;

import java.util.BitSet;
import org.junit.After;
import org.junit.Test;
import static org.junit.Assert.*;

public class AboutTest {
    private final boolean initialLanguage = L.en;
    @After public void restoreLanguage() { L.en = initialLanguage; }

    @Test public void noReasonCannotBeShared() {
        BitSet selected = new BitSet();
        assertEquals("", AboutActivity.reportText(selected, "Nota sola"));
        selected.set(80);
        assertEquals("", AboutActivity.reportText(selected, "Opción inexistente"));
    }

    @Test public void spanishReportOnlyContainsVersionSelectionAndOptionalNote() {
        L.en = false;
        BitSet reasons = new BitSet();
        reasons.set(4);
        String header = "MOVIE FILMS: " + BuildConfig.VERSION_NAME + " · Beta\n";
        assertEquals(header + "Motivo: Tráiler", AboutActivity.reportText(reasons, "  \n"));
        reasons.set(2);
        assertEquals(header + "Motivos: Búsqueda, Tráiler\nNota: No abre",
                AboutActivity.reportText(reasons, "\n No abre  "));
        reasons.clear(4);
        assertEquals(header + "Motivo: Búsqueda", AboutActivity.reportText(reasons, ""));
    }

    @Test public void reportFollowsTheAppLanguage() {
        L.en = true;
        BitSet selected = new BitSet();
        selected.set(0);
        assertEquals("MOVIE FILMS: " + AboutActivity.release() + "\nReason: The app crashes\nNote: Details",
                AboutActivity.reportText(selected, "Details"));
        selected.set(9);
        assertTrue(AboutActivity.reportText(selected, "").endsWith("Reasons: The app crashes, Other"));
    }

    @Test public void catReturnsToRestAndStaysStillWhileHanging() {
        assertEquals(20000, CatArt.CYCLE_MS);
        assertEquals(480, CatArt.FRAMES);
        for (int i = 0; i < CatArt.FRAMES; i++) {
            int f = CatArt.actionFrame(i);
            float x = CatArt.position(f);
            assertTrue(x >= 0f && x <= 1f);
            if (i < 48 || i >= 476) assertEquals(0f, x, 0.0001f);
            if (f >= 132 && f <= 205) assertEquals(1f, x, 0.0001f);
            if (f >= 264 && f <= 327) assertEquals(.56f, x, 0.0001f);
        }
    }

    @Test public void starGlintsAreShortAndStaggered() {
        for (int i = 0; i < 3; i++) {
            assertEquals(0f, MovieLogo.strength(0, i), .0001f);
            assertEquals(1f, MovieLogo.strength(1070 + i * 360, i), .0001f);
            assertEquals(0f, MovieLogo.strength(2300, i), .0001f);
            assertEquals(0f, MovieLogo.strength(8400, i), .0001f);
        }
    }
}
