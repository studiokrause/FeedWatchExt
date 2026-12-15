package de.daubli.feedwatch.view.overlays.lut;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * A color lookup table read from an Adobe/Resolve {@code .cube} file. 1D tables are expanded to a 3D one, so the
 * renderer has only one kind to handle.
 */
public final class CubeLut {

    public static class ParseException extends IOException {

        public ParseException(String message) {
            super(message);
        }
    }

    /** the largest 3D table accepted, 65 is the biggest size in use */
    public static final int MAX_SIZE = 65;

    // a 1D table becomes a cube of this size
    private static final int EXPANDED_SIZE = 33;

    /** points per axis */
    public final int size;

    /** size^3 RGB triples, red running fastest, then green, then blue, outputs in 0..1 */
    public final float[] rgb;

    /** the input range the table covers, per channel */
    public final float[] domainMin;

    public final float[] domainMax;

    private CubeLut(int size, float[] rgb, float[] domainMin, float[] domainMax) {
        this.size = size;
        this.rgb = rgb;
        this.domainMin = domainMin;
        this.domainMax = domainMax;
    }

    public static CubeLut parse(InputStream in) throws IOException {
        BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        int size1d = 0;
        int size3d = 0;
        float[] min = { 0f, 0f, 0f };
        float[] max = { 1f, 1f, 1f };
        float[] values = null;
        int count = 0;

        String line;
        while ((line = reader.readLine()) != null) {
            int hash = line.indexOf('#');
            if (hash >= 0) {
                line = line.substring(0, hash);
            }
            line = line.trim();
            if (line.isEmpty()) {
                continue;
            }
            String[] parts = line.split("\\s+");
            char first = parts[0].charAt(0);
            if (Character.isLetter(first)) {
                switch (parts[0].toUpperCase(Locale.ROOT)) {
                    case "LUT_1D_SIZE":
                        size1d = parseInt(parts, 1);
                        break;
                    case "LUT_3D_SIZE":
                        size3d = parseInt(parts, 1);
                        break;
                    case "DOMAIN_MIN":
                        min = parseTriple(parts);
                        break;
                    case "DOMAIN_MAX":
                        max = parseTriple(parts);
                        break;
                    default:
                        // TITLE and the like
                        break;
                }
                continue;
            }
            if ((size1d == 0) == (size3d == 0)) {
                throw new ParseException("The file must hold exactly one of LUT_1D_SIZE and LUT_3D_SIZE");
            }
            if (values == null) {
                int points = size3d > 0 ? checkedCube(size3d) : size1d;
                if (size3d == 0 && (size1d < 2 || size1d > 65536)) {
                    throw new ParseException("Unsupported 1D size " + size1d);
                }
                values = new float[points * 3];
            }
            float[] triple = parseTriple(parts);
            if (count >= values.length) {
                throw new ParseException("More values than the table size says");
            }
            System.arraycopy(triple, 0, values, count, 3);
            count += 3;
        }

        if (values == null || count != values.length) {
            throw new ParseException("The table is incomplete");
        }
        for (int i = 0; i < 3; i++) {
            if (!(max[i] > min[i])) {
                throw new ParseException("Invalid domain");
            }
        }
        if (size3d > 0) {
            return new CubeLut(size3d, values, min, max);
        }
        return new CubeLut(EXPANDED_SIZE, expand1d(values, size1d), min, max);
    }

    private static int checkedCube(int size) throws ParseException {
        if (size < 2 || size > MAX_SIZE) {
            throw new ParseException("Unsupported 3D size " + size);
        }
        return size * size * size;
    }

    private static int parseInt(String[] parts, int index) throws ParseException {
        try {
            return Integer.parseInt(parts[index]);
        } catch (RuntimeException e) {
            throw new ParseException("Invalid size");
        }
    }

    private static float[] parseTriple(String[] parts) throws ParseException {
        int offset = Character.isLetter(parts[0].charAt(0)) ? 1 : 0;
        if (parts.length != offset + 3) {
            throw new ParseException("Expected three values: " + String.join(" ", parts));
        }
        float[] triple = new float[3];
        try {
            for (int i = 0; i < 3; i++) {
                triple[i] = Float.parseFloat(parts[offset + i]);
            }
        } catch (NumberFormatException e) {
            throw new ParseException("Invalid number: " + String.join(" ", parts));
        }
        return triple;
    }

    /** a cube whose every channel follows that channel's curve of the 1D table */
    private static float[] expand1d(float[] curve, int curveSize) {
        int size = EXPANDED_SIZE;
        float[] cube = new float[size * size * size * 3];
        float[] lookups = new float[size * 3];
        for (int i = 0; i < size; i++) {
            float position = (float) i / (size - 1) * (curveSize - 1);
            int low = Math.min((int) position, curveSize - 2);
            float fraction = position - low;
            for (int c = 0; c < 3; c++) {
                lookups[i * 3 + c] = curve[low * 3 + c] * (1f - fraction) + curve[(low + 1) * 3 + c] * fraction;
            }
        }
        int out = 0;
        for (int b = 0; b < size; b++) {
            for (int g = 0; g < size; g++) {
                for (int r = 0; r < size; r++) {
                    cube[out++] = lookups[r * 3];
                    cube[out++] = lookups[g * 3 + 1];
                    cube[out++] = lookups[b * 3 + 2];
                }
            }
        }
        return cube;
    }
}
