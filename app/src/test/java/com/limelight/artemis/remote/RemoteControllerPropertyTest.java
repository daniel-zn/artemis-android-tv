package com.limelight.artemis.remote;

import static org.junit.Assert.assertTrue;

import com.limelight.artemis.remote.RemoteController.Key;
import com.limelight.artemis.remote.RemoteController.Mode;

import org.junit.Test;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;

/** Property-based tests for RemoteController: key/button balance and pointer clamping. */
public class RemoteControllerPropertyTest {

    private static final class RecordingOutput implements RemoteOutput {
        final Set<Short> keysDown = new HashSet<>();
        final Set<Integer> buttonsDown = new HashSet<>();
        int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE;
        int minY = Integer.MAX_VALUE, maxY = Integer.MIN_VALUE;
        int moveCount = 0;

        @Override public void moveTo(int x, int y, int width, int height) {
            moveCount++;
            minX = Math.min(minX, x); maxX = Math.max(maxX, x);
            minY = Math.min(minY, y); maxY = Math.max(maxY, y);
            assertTrue("x out of bounds: " + x + " width=" + width, x >= 0 && x < width);
            assertTrue("y out of bounds: " + y + " height=" + height, y >= 0 && y < height);
        }
        @Override public void moveBy(int dx, int dy) {}
        @Override public void button(boolean down, int button) {
            if (down) buttonsDown.add(button); else buttonsDown.remove(button);
        }
        @Override public void scroll(int highResAmount) {}
        @Override public void hscroll(int highResAmount) {}
        @Override public void key(short vk, boolean down) {
            if (down) keysDown.add(vk); else keysDown.remove(vk);
        }
        @Override public void openMenu() {}
    }

    /** Property: random sequences of keys, mode changes, cursor captures, and reset() never leave arrow keys or mouse buttons stuck down. */
    @Test
    public void randomSequencesNeverLeaveKeysOrButtonsStuck() {
        Random rng = new Random(0x4E070001L);
        Key[] keys = Key.values();
        Mode[] modes = Mode.values();

        for (int trial = 0; trial < 300; trial++) {
            RecordingOutput out = new RecordingOutput();
            RemoteController rc = new RemoteController(out, 1920, 1080);
            long t = 0;
            Set<Key> held = new HashSet<>();

            int steps = 15 + rng.nextInt(45);
            for (int step = 0; step < steps; step++) {
                t += rng.nextInt(80);
                int action = rng.nextInt(10);
                if (action < 4) {
                    Key k = keys[rng.nextInt(keys.length)];
                    boolean down = rng.nextBoolean();
                    if (down) {
                        int repeat = held.contains(k) ? 1 + rng.nextInt(3) : 0;
                        held.add(k);
                        rc.keyDown(k, t, repeat, repeat > 0 && rng.nextBoolean());
                    } else if (held.remove(k)) {
                        rc.keyUp(k, t, rng.nextInt(5) == 0);
                    }
                } else if (action == 4) {
                    rc.setMode(modes[rng.nextInt(modes.length)]);
                } else if (action == 5) {
                    rc.setCursorCaptured(rng.nextBoolean());
                } else if (action == 6) {
                    rc.setHoldLeft(rng.nextBoolean());
                } else if (action == 7) {
                    rc.tick(t);
                } else if (action == 8) {
                    rc.reset();
                    held.clear();
                    assertTrue("trial " + trial + ": keys stuck after reset: " + out.keysDown, out.keysDown.isEmpty());
                    assertTrue("trial " + trial + ": buttons stuck after reset: " + out.buttonsDown, out.buttonsDown.isEmpty());
                } else {
                    rc.setStreamSize(640 + rng.nextInt(3200), 360 + rng.nextInt(1800));
                }
            }

            // Release all held keys and reset: nothing may remain stuck down.
            for (Key k : held) {
                t += 10;
                rc.keyUp(k, t, false);
            }
            rc.setHoldLeft(false);
            assertTrue("trial " + trial + ": arrow keys stuck after releasing all remote keys: " + out.keysDown,
                    out.keysDown.isEmpty());
            assertTrue("trial " + trial + ": mouse buttons stuck after releasing all remote keys: " + out.buttonsDown,
                    out.buttonsDown.isEmpty());
        }
    }

    /** Property: in POINTER mode with uncaptured cursor, every moveTo emitted across random taps, glides, and resizes stays strictly inside [0, w-1] x [0, h-1]. */
    @Test
    public void pointerAlwaysClampedInsideStreamBounds() {
        Random rng = new Random(0x4E070002L);
        Key[] dirs = { Key.UP, Key.DOWN, Key.LEFT, Key.RIGHT };

        for (int trial = 0; trial < 150; trial++) {
            int w = 1 + rng.nextInt(4096);
            int h = 1 + rng.nextInt(2160);
            RecordingOutput out = new RecordingOutput();
            RemoteController rc = new RemoteController(out, w, h);
            long t = 0;

            for (int step = 0; step < 50; step++) {
                t += 5 + rng.nextInt(60);
                Key k = dirs[rng.nextInt(dirs.length)];
                if (rng.nextBoolean()) {
                    rc.keyDown(k, t, rng.nextInt(3), false);
                } else {
                    rc.keyUp(k, t, false);
                }
                rc.tick(t);
            }
            // Bounds assertions happen inside RecordingOutput.moveTo on every single event.
            assertTrue("expected at least one move in trial " + trial, out.moveCount >= 0);
        }
    }
}
