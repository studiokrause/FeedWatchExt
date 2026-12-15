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

        /** a gray that says little about the exposure, "key tones only" leaves the picture as it is there */
        public final boolean neutral;

        private Band(int ire, int rgb, boolean neutral) {
            this.ire = ire;
            this.color = 0xFF000000 | rgb;
            this.neutral = neutral;
        }
    }

    /** ascending, neighbors with the same color are one band */
    private static final Band[] BANDS = {
            new Band(0, 0xD938FF, false),   // bright purple
            new Band(5, 0x0000FF, false),   // blue
            new Band(10, 0x548CFF, false),  // light blue
            new Band(20, 0x4C4C4C, true),  // dark gray
            new Band(45, 0x99FF00, false),  // green
            new Band(50, 0x7F7F7F, false),  // medium gray
            new Band(55, 0xF29E9E, false),  // pink
            new Band(60, 0xB2B2B2, true),  // light gray
            new Band(80, 0xFFFF00, false),  // yellow
            new Band(95, 0xE57F00, false),  // orange
            new Band(100, 0xE53300, false), // red
    };

    private FalseColorTable() {
    }

    public static Band[] bands() {
        return BANDS.clone();
    }

    public static int colorForIre(int ire) {
        return bandForIre(ire).color;
    }

    public static Band bandForIre(int ire) {
        Band found = BANDS[0];
        for (Band band : BANDS) {
            if (ire < band.ire) {
                break;
            }
            found = band;
        }
        return found;
    }

    /**
     * @return one RGBA pixel for every level from 0 to {@link #MAX_IRE}, for a lookup texture; with {@code keyTonesOnly}
     *         the neutral grays are transparent
     */
    static byte[] lookupRgba(boolean keyTonesOnly) {
        byte[] pixels = new byte[(MAX_IRE + 1) * 4];
        for (int ire = 0; ire <= MAX_IRE; ire++) {
            Band band = bandForIre(ire);
            int color = band.color;
            pixels[ire * 4] = (byte) (color >> 16);
            pixels[ire * 4 + 1] = (byte) (color >> 8);
            pixels[ire * 4 + 2] = (byte) color;
            // transparent where the picture is to show through
            pixels[ire * 4 + 3] = (byte) (keyTonesOnly && band.neutral ? 0 : 0xFF);
        }
        return pixels;
    }
}
