package com.gathin.tvhome;

import org.junit.Test;

import static org.junit.Assert.*;

public class GamesViewTest {
    @Test public void aBoundedWindowCoversEveryCartridgeEvenBetweenSelections() {
        // The 1920-wide shelf keeps a cartridge until its centre is a full width (24 x 8) outside.
        int size = 10_000;
        assertTrue(GamesView.CART_WINDOW <= 12);
        for (int base : new int[] {0, 4, 5, 5000, size - 2}) {
            for (int step = 0; step <= 100; step++) {
                float pos = base + step / 100f;
                int first = GamesView.firstCart(pos);
                assertTrue(first >= 0);
                for (int i = 0; i < size; i++) {
                    float x = 960f + (i - pos) * 250f;
                    if (x >= -192f && x <= 1920f + 192f) {
                        assertTrue(i >= first && i < first + GamesView.CART_WINDOW);
                    }
                }
            }
        }
    }
}
