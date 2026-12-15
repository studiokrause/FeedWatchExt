package de.daubli.feedwatch.view.overlays.lut;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.junit.Test;

public class CubeLutTest {

    private static CubeLut parse(String text) throws IOException {
        return CubeLut.parse(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    public void readsA3dTableWithRedRunningFastest() throws IOException {
        CubeLut lut = parse("TITLE \"test\"\n# comment\nLUT_3D_SIZE 2\n"
                + "0 0 0\n1 0 0\n0 1 0\n1 1 0\n0 0 1\n1 0 1\n0 1 1\n1 1 1\n");

        assertEquals(2, lut.size);
        assertEquals(24, lut.rgb.length);
        // the second point is red = 1
        assertEquals(1f, lut.rgb[3], 0f);
        assertEquals(0f, lut.rgb[4], 0f);
        // the fifth is blue = 1
        assertEquals(1f, lut.rgb[14], 0f);
    }

    @Test
    public void expandsA1dTableToACube() throws IOException {
        // inverts every channel
        CubeLut lut = parse("LUT_1D_SIZE 2\n1 1 1\n0 0 0\n");

        assertEquals(33, lut.size);
        assertEquals(1f, lut.rgb[0], 1e-6f);
        int last = (33 * 33 * 33 - 1) * 3;
        assertEquals(0f, lut.rgb[last], 1e-6f);
        // red is at the middle point, the others at the first
        int middleRed = 16 * 3;
        assertEquals(0.5f, lut.rgb[middleRed], 1e-6f);
        assertEquals(1f, lut.rgb[middleRed + 1], 1e-6f);
    }

    @Test
    public void readsTheDomain() throws IOException {
        CubeLut lut = parse("LUT_3D_SIZE 2\nDOMAIN_MIN 0 0 0\nDOMAIN_MAX 2 2 2\n"
                + "0 0 0\n1 0 0\n0 1 0\n1 1 0\n0 0 1\n1 0 1\n0 1 1\n1 1 1\n");

        assertEquals(2f, lut.domainMax[0], 0f);
    }

    @Test
    public void rejectsBrokenFiles() {
        String[] broken = {
                "",
                "LUT_3D_SIZE 2\n0 0 0\n",
                "LUT_3D_SIZE 2\n0 0 0\n0 0 0\n0 0 0\n0 0 0\n0 0 0\n0 0 0\n0 0 0\n0 0 x\n",
                "LUT_3D_SIZE 200\n",
                "0 0 0\n",
                "LUT_3D_SIZE 2\nLUT_1D_SIZE 2\n0 0 0\n",
        };
        for (String text : broken) {
            try {
                parse(text);
                fail("accepted: " + text);
            } catch (IOException expected) {
                // fine
            }
        }
    }
}
