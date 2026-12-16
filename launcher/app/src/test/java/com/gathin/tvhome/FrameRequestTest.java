package com.gathin.tvhome;

import android.view.View;

import org.junit.Test;

import static org.junit.Assert.*;

public class FrameRequestTest {
    private static final class Screen extends View {
        Runnable next;
        long delay;
        int posts, draws;

        Screen() { super(null); }

        @Override public boolean postDelayed(Runnable task, long millis) {
            assertNull("two pending frames", next);
            next = task;
            delay = millis;
            posts++;
            return true;
        }

        @Override public void postOnAnimation(Runnable task) { postDelayed(task, 0); }

        @Override public boolean removeCallbacks(Runnable task) {
            assertSame(next, task);
            next = null;
            return true;
        }

        @Override public void invalidate() { draws++; }

        void tick() {
            Runnable task = next;
            next = null;
            task.run();
        }
    }

    @Test public void unrelatedDrawsNeitherMultiplyNorPostponeTheTimer() {
        Screen screen = new Screen();
        FrameRequest frame = new FrameRequest(screen);
        for (int i = 0; i < 50; i++) frame.schedule(33);
        assertEquals(1, screen.posts);
        assertEquals(33, screen.delay);
        screen.tick();
        assertEquals(1, screen.draws);
        frame.schedule(33);
        assertEquals(2, screen.posts);
    }

    @Test public void aTransitionReplacesTheSlowFrameAndIdleStopsIt() {
        Screen screen = new Screen();
        FrameRequest frame = new FrameRequest(screen);
        frame.schedule(33);
        frame.schedule(0);
        assertEquals(0, screen.delay);
        screen.tick();
        frame.schedule(0);
        frame.schedule(33);
        assertEquals(33, screen.delay);
        frame.schedule(-1);
        assertNull(screen.next);
        assertEquals(1, screen.draws);
    }

    @Test public void pauseCancelsAndResumeCanScheduleAgain() {
        Screen screen = new Screen();
        FrameRequest frame = new FrameRequest(screen);
        frame.schedule(0);
        frame.cancel();
        frame.cancel();
        assertNull(screen.next);
        frame.schedule(0);
        screen.tick();
        assertEquals(1, screen.draws);
    }
}
