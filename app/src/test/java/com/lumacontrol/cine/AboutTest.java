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

    @Test public void premiereMovesTheImageWithoutExposingAnEdge() {
        assertTrue(Premieres.scaleAt(1)-Premieres.scaleAt(0)>.14f);
        assertTrue(Premieres.panAt(1)-Premieres.panAt(0)>.05f);
        for (int n=0; n<=100; n++) {
            float t=n/100f;
            float margin = (Premieres.scaleAt(t)-1f)/2f;
            assertTrue(Math.abs(Premieres.panAt(t))<margin);
            assertTrue(Premieres.verticalAt(t)>0 && Premieres.verticalAt(t)<margin);
            assertTrue(margin-Premieres.verticalAt(t)<.02f);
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

    @Test public void doubleGapKeepsTrackingStarAndBothWordsInsideHeader() {
        // Bounds in the original artwork, including the transparent margin.
        float[] left = {40,298,546,786,850,1064,1384,1570,1634,1801,2059};
        float[] right = {276,524,764,828,1016,1336,1548,1612,1779,2037,2273};
        for (int i = 0; i < left.length; i++) {
            float a = MovieLogo.headerX(i, left[i]), b = MovieLogo.headerX(i, right[i]);
            assertEquals((right[i] - left[i]) * (i == 5 ? 1f : .51f), b - a, .001f);
            if (i == 5) assertEquals(left[i], a, .001f);
            if (i > 0) assertEquals(i == 5 || i == 6 ? 152f : 97f, a - MovieLogo.headerX(i-1, right[i-1]), .001f);
            assertTrue(a >= 28f && b <= 2313f - 28f);
        }
    }

    @Test public void proportionsMatchTheApprovedHeaderAtPhoneScale() {
        float unit = 155f / (MovieLogo.headerX(5,1336) - MovieLogo.headerX(5,1064));
        float letterScale = (MovieLogo.headerX(0,276) - MovieLogo.headerX(0,40)) / 236f;
        assertEquals(50f, 170f * letterScale * unit, 1f);
        assertEquals(55f, (MovieLogo.headerX(1,298) - MovieLogo.headerX(0,276)) * unit, 1f);
        for (int point : new int[]{1064,1200,1336}) {
            assertEquals(point, MovieLogo.headerX(5,point), .001f);
        }
    }
}
