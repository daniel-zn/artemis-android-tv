package com.limelight.artemis.remote;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;

/** Property-based tests for KeyCombos and Modifiers. */
public class KeyCombosPropertyTest {

    private static final short[] ALL_MOD_VKS = {
            KeyCombos.VK_SHIFT, KeyCombos.VK_LSHIFT, KeyCombos.VK_RSHIFT,
            KeyCombos.VK_CONTROL, KeyCombos.VK_LCONTROL, KeyCombos.VK_RCONTROL,
            KeyCombos.VK_MENU, KeyCombos.VK_LMENU, KeyCombos.VK_RMENU,
            KeyCombos.VK_LWIN, KeyCombos.VK_RWIN,
            KeyCombos.VK_TAB, KeyCombos.VK_ESCAPE
    };

    private static int expectedMask(Set<Short> held) {
        int mask = 0;
        if (held.contains(KeyCombos.VK_SHIFT) || held.contains(KeyCombos.VK_LSHIFT) || held.contains(KeyCombos.VK_RSHIFT)) {
            mask |= KeyCombos.Modifiers.SHIFT;
        }
        if (held.contains(KeyCombos.VK_CONTROL) || held.contains(KeyCombos.VK_LCONTROL) || held.contains(KeyCombos.VK_RCONTROL)) {
            mask |= KeyCombos.Modifiers.CTRL;
        }
        if (held.contains(KeyCombos.VK_MENU) || held.contains(KeyCombos.VK_LMENU) || held.contains(KeyCombos.VK_RMENU)) {
            mask |= KeyCombos.Modifiers.ALT;
        }
        if (held.contains(KeyCombos.VK_LWIN) || held.contains(KeyCombos.VK_RWIN)) {
            mask |= KeyCombos.Modifiers.META;
        }
        return mask;
    }

    /** Property: Modifiers.current() always equals the exact modifier mask of all currently held left/right/generic modifier VKs. */
    @Test
    public void modifiersAlwaysMatchReferenceHeldKeySet() {
        Random rng = new Random(0xC04B0001L);
        for (int trial = 0; trial < 300; trial++) {
            KeyCombos.Modifiers mods = new KeyCombos.Modifiers();
            Set<Short> held = new HashSet<>();

            for (int step = 0; step < 60; step++) {
                short vk = ALL_MOD_VKS[rng.nextInt(ALL_MOD_VKS.length)];
                boolean down = rng.nextBoolean();
                if (down) held.add(vk); else held.remove(vk);
                int got = mods.update(vk, down);
                int want = expectedMask(held);
                assertEquals("trial " + trial + " step " + step + " vk=" + vk + " down=" + down, want, got);
                assertEquals(want, mods.current());
            }

            // Release all held keys: mask must return to 0.
            for (short vk : held) {
                mods.update(vk, false);
            }
            assertEquals(0, mods.current());
        }
    }

    /** Property: sending any sequence of KeyCombos leaves zero keys and zero modifiers held afterwards. */
    @Test
    public void combosAlwaysBalancePressAndRelease() {
        Random rng = new Random(0xC04B0002L);
        KeyCombos.Combo[] combos = KeyCombos.Combo.values();
        Set<Short> downKeys = new HashSet<>();
        KeyCombos.Modifiers mods = new KeyCombos.Modifiers();

        RemoteOutput out = new RemoteOutput() {
            @Override public void moveTo(int x, int y, int width, int height) {}
            @Override public void moveBy(int dx, int dy) {}
            @Override public void button(boolean down, int button) {}
            @Override public void scroll(int highResAmount) {}
            @Override public void hscroll(int highResAmount) {}
            @Override public void key(short vk, boolean down) {
                if (down) downKeys.add(vk); else downKeys.remove(vk);
                mods.update(vk, down);
            }
            @Override public void openMenu() {}
        };

        for (int i = 0; i < 200; i++) {
            KeyCombos.send(combos[rng.nextInt(combos.length)], out);
            assertTrue("keys stuck after combo", downKeys.isEmpty());
            assertEquals("modifiers stuck after combo", 0, mods.current());
        }
    }
}
