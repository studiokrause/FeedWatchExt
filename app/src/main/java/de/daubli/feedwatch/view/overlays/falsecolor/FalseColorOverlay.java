package de.daubli.feedwatch.view.overlays.falsecolor;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

import android.opengl.GLES20;
import de.daubli.feedwatch.view.overlays.Overlay;

/**
 * Replaces the picture by the color of each pixel's brightness, see {@link FalseColorTable}. With "key tones only"
 * the neutral grays are transparent and show the picture drawn below.
 */
public class FalseColorOverlay extends Overlay {

    //@formatter:off
    private static final String VERTEX_SHADER =
            "attribute vec4 aPosition;" +
            "attribute vec2 aTexCoord;" +
            "varying vec2 vTexCoord;" +
            "void main() {" +
            "  gl_Position = aPosition;" +
            "  vTexCoord = aTexCoord;" +
            "}";

    private static final String FRAGMENT_SHADER =
            "precision mediump float;" +
            "uniform sampler2D uTexture;" +
            "uniform sampler2D uColors;" +
            "varying vec2 vTexCoord;" +
            "void main() {" +
            "  vec3 rgb = texture2D(uTexture, vTexCoord).rgb;" +
            // Y' with Rec. 709 weights, like the zebra and the waveform
            "  float yprime = dot(rgb, vec3(0.2126, 0.7152, 0.0722));" +
            // the offset keeps a level that lies on a band's edge out of the band below despite rounding
            "  float ire = floor(clamp(yprime, 0.0, 1.0) * 100.0 + 0.05);" +
            "  gl_FragColor = texture2D(uColors, vec2((ire + 0.5) / 101.0, 0.5));" +
            "}";
    //@formatter:on

    private final FloatBuffer vertexBuffer =
            ByteBuffer.allocateDirect(8 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();

    private final FloatBuffer texCoordBuffer =
            ByteBuffer.allocateDirect(8 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();

    private int program;

    private int colorTexture;

    private int aPosition;

    private int aTexCoord;

    private int uTexture;

    private int uColors;

    private volatile boolean keyTonesOnly;

    private boolean colorsUploadedForKeyTones;

    public void setKeyTonesOnly(boolean keyTonesOnly) {
        this.keyTonesOnly = keyTonesOnly;
    }

    @Override
    public void draw(int videoTextureId, int videoRectLeft, int videoRectTop, int videoRectWidth, int videoRectHeight,
            int surfaceWidth, int surfaceHeight) {
        // a new GL context, e.g. after the app was in the background, has lost the program
        if (program == 0 || !GLES20.glIsProgram(program)) {
            initGL();
        }
        GLES20.glUseProgram(program);
        boolean keyTones = keyTonesOnly;
        if (keyTones != colorsUploadedForKeyTones) {
            uploadColors(keyTones);
        }

        float left = 2f * videoRectLeft / surfaceWidth - 1f;
        float right = 2f * (videoRectLeft + videoRectWidth) / surfaceWidth - 1f;
        float top = 1f - 2f * videoRectTop / surfaceHeight;
        float bottom = 1f - 2f * (videoRectTop + videoRectHeight) / surfaceHeight;
        vertexBuffer.clear();
        vertexBuffer.put(new float[] { left, top, left, bottom, right, top, right, bottom }).position(0);

        // the same rect in the surface sized video texture, which is upside down compared to the screen
        float u0 = (float) videoRectLeft / surfaceWidth;
        float u1 = (float) (videoRectLeft + videoRectWidth) / surfaceWidth;
        float v0 = (float) (videoRectTop + videoRectHeight) / surfaceHeight;
        float v1 = (float) videoRectTop / surfaceHeight;
        texCoordBuffer.clear();
        texCoordBuffer.put(new float[] { u0, v0, u0, v1, u1, v0, u1, v1 }).position(0);

        if (keyTones) {
            GLES20.glEnable(GLES20.GL_BLEND);
            // the alpha of the window surface stays as it is
            GLES20.glBlendFuncSeparate(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA, GLES20.GL_ZERO,
                    GLES20.GL_ONE);
        } else {
            GLES20.glDisable(GLES20.GL_BLEND);
        }

        GLES20.glVertexAttribPointer(aPosition, 2, GLES20.GL_FLOAT, false, 0, vertexBuffer);
        GLES20.glEnableVertexAttribArray(aPosition);
        GLES20.glVertexAttribPointer(aTexCoord, 2, GLES20.GL_FLOAT, false, 0, texCoordBuffer);
        GLES20.glEnableVertexAttribArray(aTexCoord);

        GLES20.glActiveTexture(GLES20.GL_TEXTURE1);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, colorTexture);
        GLES20.glUniform1i(uColors, 1);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, videoTextureId);
        GLES20.glUniform1i(uTexture, 0);

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);

        GLES20.glDisableVertexAttribArray(aPosition);
        GLES20.glDisableVertexAttribArray(aTexCoord);
        GLES20.glDisable(GLES20.GL_BLEND);
    }

    private void initGL() {
        program = GLES20.glCreateProgram();
        int vertexShader = compileShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER);
        int fragmentShader = compileShader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER);
        GLES20.glAttachShader(program, vertexShader);
        GLES20.glAttachShader(program, fragmentShader);
        GLES20.glLinkProgram(program);

        int[] linkStatus = new int[1];
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linkStatus, 0);
        if (linkStatus[0] == 0) {
            throw new RuntimeException("Program link failed: " + GLES20.glGetProgramInfoLog(program));
        }
        GLES20.glDeleteShader(vertexShader);
        GLES20.glDeleteShader(fragmentShader);

        aPosition = GLES20.glGetAttribLocation(program, "aPosition");
        aTexCoord = GLES20.glGetAttribLocation(program, "aTexCoord");
        uTexture = GLES20.glGetUniformLocation(program, "uTexture");
        uColors = GLES20.glGetUniformLocation(program, "uColors");

        int[] textures = new int[1];
        GLES20.glGenTextures(1, textures, 0);
        colorTexture = textures[0];
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, colorTexture);
        // nearest, neighboring bands must not blend into each other
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_NEAREST);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
        uploadColors(keyTonesOnly);
    }

    private void uploadColors(boolean keyTones) {
        byte[] pixels = FalseColorTable.lookupRgba(keyTones);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, colorTexture);
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, pixels.length / 4, 1, 0, GLES20.GL_RGBA,
                GLES20.GL_UNSIGNED_BYTE, ByteBuffer.wrap(pixels));
        colorsUploadedForKeyTones = keyTones;
    }

    private int compileShader(int type, String code) {
        int shader = GLES20.glCreateShader(type);
        GLES20.glShaderSource(shader, code);
        GLES20.glCompileShader(shader);

        int[] compiled = new int[1];
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0);
        if (compiled[0] == 0) {
            String log = GLES20.glGetShaderInfoLog(shader);
            GLES20.glDeleteShader(shader);
            throw new RuntimeException("Shader compile failed: " + log);
        }
        return shader;
    }
}
