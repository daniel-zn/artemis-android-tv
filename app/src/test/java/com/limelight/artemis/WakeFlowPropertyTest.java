package com.limelight.artemis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.limelight.artemis.WakeFlow.Result;

import org.junit.Test;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Queue;
import java.util.Set;

/** Exhaustive BFS verification of WakeFlow state-machine invariants. */
public class WakeFlowPropertyTest {

    private static final class State {
        final String uuid; // null, "A", or "B"
        final long elapsed; // bucketed: 0, 45_000, 90_000

        State(String uuid, long elapsed) {
            this.uuid = uuid;
            this.elapsed = elapsed;
        }

        String key() {
            return String.valueOf(uuid) + "@" + elapsed;
        }
    }

    /** Exhaustive BFS: every reachable WakeFlow state produces at most one OPEN or GAVE_UP per wake, clears waking state on terminal result, and ignores unrelated PCs. */
    @Test
    public void exhaustiveBfsAtMostOneOutcomePerWake() {
        String[] pcs = { "A", "B" };
        long[] deltas = { 0L, 45_000L, WakeFlow.TIMEOUT_MS };

        Set<String> visited = new HashSet<>();
        Queue<State> q = new ArrayDeque<>();
        State init = new State(null, 0);
        visited.add(init.key());
        q.add(init);

        while (!q.isEmpty()) {
            State s = q.poll();

            // Helper to reconstruct a WakeFlow at state s
            // 1. start(pc, 0)
            for (String pc : pcs) {
                WakeFlow wf = make(s);
                wf.start(pc, 0);
                assertTrue(wf.isWaking());
                assertEquals(pc, wf.waking());
                enqueue(visited, q, new State(pc, 0));
            }

            // 2. cancel()
            {
                WakeFlow wf = make(s);
                wf.cancel();
                assertFalse(wf.isWaking());
                enqueue(visited, q, new State(null, 0));
            }

            // 3. onPoll(pc, online, t)
            for (String pc : pcs) {
                for (boolean online : new boolean[]{ false, true }) {
                    for (long dt : deltas) {
                        WakeFlow wf = make(s);
                        long now = Math.min(WakeFlow.TIMEOUT_MS, s.elapsed + dt);
                        Result r = wf.onPoll(pc, online, now);

                        if (s.uuid == null || !s.uuid.equals(pc)) {
                            assertEquals(Result.NONE, r);
                            assertEquals(s.uuid, wf.waking());
                        } else if (online) {
                            assertEquals(Result.OPEN, r);
                            assertFalse(wf.isWaking());
                            // Immediate subsequent poll or tick must be NONE
                            assertEquals(Result.NONE, wf.onPoll(pc, true, now));
                            assertEquals(Result.NONE, wf.tick(now + WakeFlow.TIMEOUT_MS));
                        } else if (now >= WakeFlow.TIMEOUT_MS) {
                            assertEquals(Result.GAVE_UP, r);
                            assertFalse(wf.isWaking());
                            assertEquals(Result.NONE, wf.tick(now + WakeFlow.TIMEOUT_MS));
                        } else {
                            assertEquals(Result.NONE, r);
                            assertTrue(wf.isWaking());
                        }
                        enqueue(visited, q, new State(wf.waking(), wf.isWaking() ? now : 0));
                    }
                }
            }

            // 4. tick(t)
            for (long dt : deltas) {
                WakeFlow wf = make(s);
                long now = Math.min(WakeFlow.TIMEOUT_MS, s.elapsed + dt);
                Result r = wf.tick(now);
                if (s.uuid != null && now >= WakeFlow.TIMEOUT_MS) {
                    assertEquals(Result.GAVE_UP, r);
                    assertFalse(wf.isWaking());
                } else {
                    assertEquals(Result.NONE, r);
                }
                enqueue(visited, q, new State(wf.waking(), wf.isWaking() ? now : 0));
            }
        }

        assertTrue("BFS should explore multiple states", visited.size() >= 5);
    }

    private static WakeFlow make(State s) {
        WakeFlow wf = new WakeFlow();
        if (s.uuid != null) {
            wf.start(s.uuid, 0);
        }
        return wf;
    }

    private static void enqueue(Set<String> visited, Queue<State> q, State next) {
        if (visited.add(next.key())) {
            q.add(next);
        }
    }
}
