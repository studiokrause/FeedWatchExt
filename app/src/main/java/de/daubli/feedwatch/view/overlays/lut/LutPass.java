package de.daubli.feedwatch.view.overlays.lut;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

import android.opengl.GLES20;

/**
 * Draws a texture through a 3D color lookup table, inside the video rect only so the bars around it stay black.
 * GLES 2 has no 3D textures, so the table is kept as a grid of its blue slices in a 2D texture and interpolated
 * across the slices in the shader. The setters may be called from any thread, the rest is for the GL thread.
 */
public class LutPass {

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
            "#ifdef GL_FRAGMENT_PRECISION_HIGH\n" +
            "precision highp float;\n" +
            "#else\n" +
            "precision mediump float;\n" +
            "#endif\n" +
            "uniform sampler2D uTexture;" +
            "uniform sampler2D uLut;" +
            "uniform float uSize;" +        // points per axis
            "uniform vec2 uGrid;" +         // slices per row and column of the slice grid
            "uniform vec3 uDomainMin;" +
            "uniform vec3 uDomainMax;" +
            "uniform vec4 uRect;" +         // the video: u0, v0, u1, v1
            "varying vec2 vTexCoord;" +
            "vec3 slice(float index, vec2 rg) {" +
            "  float col = mod(index, uGrid.x);" +
            "  float row = floor(index / uGrid.x);" +
            "  vec2 px = vec2(col * uSize + rg.x * (uSize - 1.0) + 0.5, row * uSize + rg.y * (uSize - 1.0) + 0.5);" +
            "  return texture2D(uLut, px / (uGrid * uSize)).rgb;" +
            "}" +
            "void main() {" +
            "  vec3 c = texture2D(uTexture, vTexCoord).rgb;" +
            "  if (vTexCoord.x < uRect.x || vTexCoord.x > uRect.z || vTexCoord.y < uRect.y || vTexCoord.y > uRect.w) {" +
            "    gl_FragColor = vec4(c, 1.0);" +
            "    return;" +
            "  }" +
            "  vec3 p = clamp((c - uDomainMin) / (uDomainMax - uDomainMin), 0.0, 1.0);" +
            "  float b = p.b * (uSize - 1.0);" +
            "  float b0 = floor(b);" +
            "  float b1 = min(b0 + 1.0, uSize - 1.0);" +
            "  gl_FragColor = vec4(mix(slice(b0, p.rg), slice(b1, p.rg), b - b0), 1.0);" +
            "}";
    //@formatter:on

    private static final float[] VERTICES = { -1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f };

    private static final float[] TEXCOORDS = { 0f, 0f, 1f, 0f, 0f, 1f, 1f, 1f };

    private final FloatBuffer vertexBuffer =
            ByteBuffer.allocateDirect(VERTICES.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();

    private final FloatBuffer texCoordBuffer =
            ByteBuffer.allocateDirect(TEXCOORDS.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();

    private volatile CubeLut lut;

    private CubeLut uploaded;

    private int program;

    private int lutTexture;

    private int gridColumns;

    private int gridRows;

    private int aPosition;

    private int aTexCoord;

    private int uTexture;

    private int uLut;

    private int uSize;

    private int uGrid;

    private int uDomainMin;

    private int uDomainMax;

    private int uRect;

    public LutPass() {
        vertexBuffer.put(VERTICES).position(0);
        texCoordBuffer.put(TEXCOORDS).position(0);
    }

    /** null removes the table */
    public void setLut(CubeLut lut) {
        this.lut = lut;
    }

    public boolean isActive() {
        return lut != null;
    }

    /**
     * Draws {@code texture} through the table into the framebuffer bound at the moment, over its whole viewport.
     * The video rect is in pixels of the surface, from its top left.
     */
    public void apply(int texture, int videoLeft, int videoTop, int videoWidth, int videoHeight, int surfaceWidth,
            int surfaceHeight) {
        CubeLut current = lut;
        if (current == null) {
            return;
        }
        if (program == 0 || !GLES20.glIsProgram(program)) {
            initProgram();
            uploaded = null;
            lutTexture = 0;
        }
        if (uploaded != current) {
            upload(current);
        }

        GLES20.glUseProgram(program);
        GLES20.glDisable(GLES20.GL_BLEND);

        GLES20.glUniform1f(uSize, current.size);
        GLES20.glUniform2f(uGrid, gridColumns, gridRows);
        GLES20.glUniform3fv(uDomainMin, 1, current.domainMin, 0);
        GLES20.glUniform3fv(uDomainMax, 1, current.domainMax, 0);
        // the texture holds the screen picture, its t = 0 is the bottom
        GLES20.glUniform4f(uRect, (float) videoLeft / surfaceWidth, 1f - (float) (videoTop + videoHeight) / surfaceHeight,
                (float) (videoLeft + videoWidth) / surfaceWidth, 1f - (float) videoTop / surfaceHeight);

        GLES20.glVertexAttribPointer(aPosition, 2, GLES20.GL_FLOAT, false, 0, vertexBuffer);
        GLES20.glEnableVertexAttribArray(aPosition);
        GLES20.glVertexAttribPointer(aTexCoord, 2, GLES20.GL_FLOAT, false, 0, texCoordBuffer);
        GLES20.glEnableVertexAttribArray(aTexCoord);

        GLES20.glActiveTexture(GLES20.GL_TEXTURE1);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, lutTexture);
        GLES20.glUniform1i(uLut, 1);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture);
        GLES20.glUniform1i(uTexture, 0);

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);

        GLES20.glDisableVertexAttribArray(aPosition);
        GLES20.glDisableVertexAttribArray(aTexCoord);
    }

    private void upload(CubeLut table) {
        int size = table.size;
        gridColumns = (int) Math.ceil(Math.sqrt(size));
        gridRows = (int) Math.ceil((double) size / gridColumns);
        int width = gridColumns * size;
        int height = gridRows * size;

        byte[] pixels = new byte[width * height * 4];
        for (int b = 0; b < size; b++) {
            int originX = (b % gridColumns) * size;
            int originY = (b / gridColumns) * size;
            for (int g = 0; g < size; g++) {
                for (int r = 0; r < size; r++) {
                    int source = ((b * size + g) * size + r) * 3;
                    int target = ((originY + g) * width + originX + r) * 4;
                    for (int c = 0; c < 3; c++) {
                        float value = Math.max(0f, Math.min(1f, table.rgb[source + c]));
                        pixels[target + c] = (byte) Math.round(value * 255f);
                    }
                    pixels[target + 3] = (byte) 0xFF;
                }
            }
        }

        if (lutTexture == 0) {
            int[] textures = new int[1];
            GLES20.glGenTextures(1, textures, 0);
            lutTexture = textures[0];
        }
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, lutTexture);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 1);
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, width, height, 0, GLES20.GL_RGBA,
                GLES20.GL_UNSIGNED_BYTE, ByteBuffer.wrap(pixels));
        uploaded = table;
    }

    private void initProgram() {
        int vertexShader = compileShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER);
        int fragmentShader = compileShader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER);
        program = GLES20.glCreateProgram();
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
        uLut = GLES20.glGetUniformLocation(program, "uLut");
        uSize = GLES20.glGetUniformLocation(program, "uSize");
        uGrid = GLES20.glGetUniformLocation(program, "uGrid");
        uDomainMin = GLES20.glGetUniformLocation(program, "uDomainMin");
        uDomainMax = GLES20.glGetUniformLocation(program, "uDomainMax");
        uRect = GLES20.glGetUniformLocation(program, "uRect");
    }

    private static int compileShader(int type, String code) {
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
