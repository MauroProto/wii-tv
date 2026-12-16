package com.gathin.tvhome;

import android.view.View;

/** One pending redraw per view. A key, clock tick or pointer update can draw before the timer fires. */
final class FrameRequest implements Runnable {
    private final View view;
    private long pending = -1;

    FrameRequest(View view) {
        this.view = view;
    }

    /** Negative waits for input, zero follows the display and a positive delay paces a slower animation. */
    void schedule(long delayMs) {
        if (pending == delayMs) return;
        cancel();
        if (delayMs < 0) return;
        pending = delayMs;
        if (delayMs == 0) view.postOnAnimation(this);
        else if (!view.postDelayed(this, delayMs)) pending = -1;
    }

    void cancel() {
        if (pending < 0) return;
        view.removeCallbacks(this);
        pending = -1;
    }

    @Override public void run() {
        if (pending < 0) return;
        pending = -1;
        view.invalidate();
    }
}
