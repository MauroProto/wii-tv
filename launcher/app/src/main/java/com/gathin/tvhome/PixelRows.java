package com.gathin.tvhome;

/** Renders a backdrop into a reusable strip instead of keeping a second screen's worth of pixels. */
final class PixelRows {
    private PixelRows() {}

    private static final int STRIP_HEIGHT = 32;

    interface Row {
        void draw(int y, int[] pixels, int offset);
    }

    interface Target {
        /** Consume the strip before returning. False stops a render superseded by a resize. */
        boolean write(int[] pixels, int top, int rows);
    }

    static boolean render(int width, int height, Target target, Row row) {
        int[] pixels = new int[width * Math.min(STRIP_HEIGHT, height)];
        for (int top = 0; top < height; top += STRIP_HEIGHT) {
            int rows = Math.min(STRIP_HEIGHT, height - top);
            for (int i = 0; i < rows; i++) row.draw(top + i, pixels, i * width);
            if (!target.write(pixels, top, rows)) return false;
        }
        return true;
    }
}
