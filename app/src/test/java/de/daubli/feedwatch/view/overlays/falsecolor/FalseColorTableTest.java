package de.daubli.feedwatch.view.overlays.falsecolor;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class FalseColorTableTest {

    @Test
    public void bandsStartAtTheirLevel() {
        assertEquals(0xFFD938FF, FalseColorTable.colorForIre(0));
        assertEquals(0xFFD938FF, FalseColorTable.colorForIre(4));
        assertEquals(0xFF0000FF, FalseColorTable.colorForIre(5));
        assertEquals(0xFF99FF00, FalseColorTable.colorForIre(45));
        assertEquals(0xFF7F7F7F, FalseColorTable.colorForIre(50));
        assertEquals(0xFFE57F00, FalseColorTable.colorForIre(99));
        assertEquals(0xFFE53300, FalseColorTable.colorForIre(100));
    }

    @Test
    public void lookupTextureHasOnePixelPerLevel() {
        byte[] pixels = FalseColorTable.lookupRgba();

        assertEquals((FalseColorTable.MAX_IRE + 1) * 4, pixels.length);
        // 55 IRE is pink
        assertEquals((byte) 0xF2, pixels[55 * 4]);
        assertEquals((byte) 0x9E, pixels[55 * 4 + 1]);
        assertEquals((byte) 0x9E, pixels[55 * 4 + 2]);
        assertEquals((byte) 0xFF, pixels[55 * 4 + 3]);
    }
}
