package com.limelight.artemis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.limelight.artemis.TvMode.Choice;
import com.limelight.artemis.TvMode.Mode;

import org.junit.Test;

import java.util.Random;

/** Property-based tests for TvMode resolution, refresh rate, decoder cap, and migration. */
public class TvModePropertyTest {

    private static boolean isStandardSize(int w, int h) {
        for (int[] s : TvMode.STANDARD_SIZES) {
            if (s[0] == w && s[1] == h) return true;
        }
        return false;
    }

    /** Property: for any random TV mode, orientation, refresh rate, and decoder cap, pick() returns a standard size, fps in [48, 120], and ignores nonsense (< 720p) decoder caps. */
    @Test
    public void randomTvModesAlwaysProduceValidStandardChoiceAndIgnoreNonsenseDecoder() {
        Random rng = new Random(0x70400001L);
        for (int trial = 0; trial < 400; trial++) {
            int cw = rng.nextInt(9000) - 500;
            int ch = rng.nextInt(5000) - 500;
            float hz = rng.nextInt(8) == 0 ? Float.NaN : (rng.nextFloat() * 200f - 10f);
            Mode current = rng.nextInt(6) == 0 ? null : new Mode(cw, ch, hz);

            int nSup = rng.nextInt(5);
            Mode[] supported = new Mode[nSup];
            for (int i = 0; i < nSup; i++) {
                supported[i] = new Mode(rng.nextInt(5000), rng.nextInt(3000), rng.nextFloat() * 144f);
            }

            int[] dec = null;
            int decKind = rng.nextInt(4);
            if (decKind == 1) {
                dec = new int[]{ 1280 + rng.nextInt(3000), 720 + rng.nextInt(2000) };
            } else if (decKind == 2) {
                // Nonsense decoder reporting less than 720p must be treated identically to null (unknown).
                dec = new int[]{ rng.nextInt(1280), rng.nextInt(720) };
            } else if (decKind == 3) {
                dec = new int[]{ 3840, 2160 };
            }

            Choice c = TvMode.pick(current, supported, dec);
            assertTrue("trial " + trial + ": non-standard size " + c, isStandardSize(c.width, c.height));
            assertTrue("trial " + trial + ": fps out of [48, 120]: " + c.fps, c.fps >= 48 && c.fps <= 120);

            if (decKind == 2) {
                Choice withoutDec = TvMode.pick(current, supported, null);
                assertEquals("trial " + trial + ": nonsense decoder (<720p) must count as unknown",
                        withoutDec, c);
            }
        }
    }

    /** Property: migrateResolution and migrateFps are idempotent across arbitrary stored values. */
    @Test
    public void migrationIsIdempotent() {
        String[] resValues = { null, "", "auto", "1280x720", "1920x1080", "2560x1440", "3840x2160" };
        String[] fpsValues = { null, "", "auto", "30", "60", "90", "120" };

        for (String r : resValues) {
            String once = TvMode.migrateResolution(r);
            assertEquals(once, TvMode.migrateResolution(once));
        }
        for (String f : fpsValues) {
            String once = TvMode.migrateFps(f);
            assertEquals(once, TvMode.migrateFps(once));
        }
    }
}
