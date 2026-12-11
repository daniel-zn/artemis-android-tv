package com.limelight.artemis;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/** Structural invariant tests for Artemis TV app card shape and layout XMLs. */
public class TvCardShapeTest {

    private static String readRes(String relPath) throws Exception {
        File direct = new File("src/main/res/" + relPath);
        File fromRoot = new File("app/src/main/res/" + relPath);
        File target = direct.exists() ? direct : fromRoot;
        assertTrue("Missing resource file: " + relPath, target.exists());
        return new String(Files.readAllBytes(target.toPath()), StandardCharsets.UTF_8);
    }

    /** Invariant: both TV card layouts wrap art in a rounded card with the focus ring and place the active green dot outside the card so nothing covers the art. */
    @Test
    public void tvCardLayoutsKeepRoundedArtAndDotOutsideCard() throws Exception {
        for (String layout : new String[]{ "layout/app_grid_item.xml", "layout/app_grid_item_small.xml" }) {
            String xml = readRes(layout);
            assertTrue(layout + ": missing @+id/grid_card", xml.contains("android:id=\"@+id/grid_card\""));
            assertTrue(layout + ": card must use artemis_app_card background",
                    xml.contains("android:background=\"@drawable/artemis_app_card\""));
            assertTrue(layout + ": card must use artemis_app_card_ring foreground",
                    xml.contains("android:foreground=\"@drawable/artemis_app_card_ring\""));
            assertTrue(layout + ": art must use centerCrop", xml.contains("android:scaleType=\"centerCrop\""));
            assertTrue(layout + ": running indicator must use artemis_active_dot",
                    xml.contains("android:src=\"@drawable/artemis_active_dot\""));

            int cardClose = xml.indexOf("</FrameLayout>");
            int overlayPos = xml.indexOf("android:id=\"@+id/grid_overlay\"");
            assertTrue(layout + ": grid_overlay must sit outside grid_card so nothing covers the art",
                    cardClose > 0 && overlayPos > cardClose);
        }

        String cardDrawable = readRes("drawable/artemis_app_card.xml");
        assertTrue("artemis_app_card must be a rectangle with @dimen/artemis_card_radius",
                cardDrawable.contains("android:shape=\"rectangle\"")
                        && cardDrawable.contains("android:radius=\"@dimen/artemis_card_radius\""));

        String ringDrawable = readRes("drawable/artemis_app_card_ring.xml");
        assertTrue("artemis_app_card_ring must use 10.5dp inner radius (12dp - half 3dp stroke) and gold stroke",
                ringDrawable.contains("android:radius=\"10.5dp\"")
                        && ringDrawable.contains("android:color=\"@color/artemis_gold\""));
        assertFalse("artemis_app_card_ring must not have a solid fill covering art",
                ringDrawable.contains("<solid"));
    }
}
