package com.gathin.tvhome;

import org.junit.Test;

import java.util.Arrays;

import static org.junit.Assert.*;

public class BackdropTest {
    @Test public void smallFramesMatchTheOriginalPixelsIncludingTheLastPartialStrip() {
        int w = 173, h = 97;
        int[] image = new int[w * h];
        PixelRows.Target target = (pixels, top, rows) -> {
            System.arraycopy(pixels, 0, image, top * w, rows * w);
            return true;
        };
        // ARGB hashes from the full-frame renderers. A synthetic tile exercises texture sampling.
        assertTrue(WiiBase.backdrop(w, h, target));
        assertEquals(0x2E01F20A, Arrays.hashCode(image));
        assertTrue(MiiFloor.render(w, h, null, target));
        assertEquals(0xD713D9B4, Arrays.hashCode(image));
        int[] tile = new int[256 * 256];
        for (int i = 0; i < tile.length; i++) tile[i] = 0xFF000000 | (i * 0x010305 & 0xFFFFFF);
        assertTrue(MiiFloor.render(w, h, tile, target));
        assertEquals(0x44804DDA, Arrays.hashCode(image));
        assertTrue(MiiFloor.render(w, h, new int[1], target));
        assertEquals(0xD713D9B4, Arrays.hashCode(image));
    }

    @Test public void uhdReusesAtMostHalfAMegabyteOfPixelStorage() {
        int width = 3840, height = 2160;
        PixelRows.Target target = new PixelRows.Target() {
            int[] first;

            @Override public boolean write(int[] pixels, int top, int rows) {
                if (top == 0) first = pixels;
                assertSame(first, pixels);
                assertTrue(pixels.length * Integer.BYTES <= 512 * 1024);
                for (int i = 0; i < rows; i++) assertEquals(top + i, pixels[i * width]);
                return true;
            }
        };
        assertTrue(PixelRows.render(width, height, target, (y, pixels, offset) -> pixels[offset] = y));
    }

    @Test public void obsoleteRenderStopsAfterTheFirstRejectedStrip() {
        PixelRows.Target cancel = (pixels, top, rows) -> {
            assertEquals(0, top);
            assertTrue(rows > 0 && rows < 180);
            return false;
        };
        assertFalse(WiiBase.backdrop(320, 180, cancel));
        assertFalse(MiiFloor.render(320, 180, null, cancel));
    }
}
