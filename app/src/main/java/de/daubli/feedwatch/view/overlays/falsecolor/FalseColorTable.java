package de.daubli.feedwatch.view.overlays.falsecolor;

/**
 * The exposure bands of the false color mode, the same as in NDI Monitor for Android. A band reaches from its level
 * to the level of the next one.
 */
public final class FalseColorTable {

    /** levels are 0..100 IRE, 100 stands for clipped white */
    public static final int MAX_IRE = 100;

    public static final class Band {

        public final int ire;

        /** opaque ARGB */
        public final int color;

        private Band(int ire, int rgb) {
            this.ire = ire;
            this.color = 0xFF000000 | rgb;
        }
    }

    /** ascending, neighbors with the same color are one band */
    private static final Band[] BANDS = {
            new Band(0, 0xD938FF),   // bright purple
            new Band(5, 0x0000FF),   // blue
            new Band(10, 0x548CFF),  // light blue
            new Band(20, 0x4C4C4C),  // dark gray
            new Band(45, 0x99FF00),  // green
            new Band(50, 0x7F7F7F),  // medium gray
            new Band(55, 0xF29E9E),  // pink
            new Band(60, 0xB2B2B2),  // light gray
            new Band(80, 0xFFFF00),  // yellow
            new Band(95, 0xE57F00),  // orange
            new Band(100, 0xE53300), // red
    };

    private FalseColorTable() {
    }

    public static Band[] bands() {
        return BANDS.clone();
    }

    public static int colorForIre(int ire) {
        int color = BANDS[0].color;
        for (Band band : BANDS) {
            if (ire < band.ire) {
                break;
            }
            color = band.color;
        }
        return color;
    }

    /**
     * @return one RGBA pixel for every level from 0 to {@link #MAX_IRE}, for a lookup texture
     */
    static byte[] lookupRgba() {
        byte[] pixels = new byte[(MAX_IRE + 1) * 4];
        for (int ire = 0; ire <= MAX_IRE; ire++) {
            int color = colorForIre(ire);
            pixels[ire * 4] = (byte) (color >> 16);
            pixels[ire * 4 + 1] = (byte) (color >> 8);
            pixels[ire * 4 + 2] = (byte) color;
            pixels[ire * 4 + 3] = (byte) 0xFF;
        }
        return pixels;
    }
}
