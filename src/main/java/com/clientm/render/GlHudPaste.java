package com.clientm.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import com.clientm.ClientM;

/**
 * Pastes Angelica's cached HUD only where there is HUD, on OpenGL. Angelica pastes the HUD image over the whole screen
 * every frame (about 120 us of graphics card time at 1080p on a GTX 1660 SUPER), although the HUD covers a small part
 * of it. Here, each time the HUD image has been drawn again, the graphics card notes in a small mask which 32x32 tiles
 * have any visible pixel; the paste draws one square per tile, and the vertex shader drops the empty tiles.
 * CLIENTM_GL_HUD_PASTE=0 turns it off.
 */
public final class GlHudPaste {

    private static final int TILE = 32;
    private static boolean failed = "0".equals(System.getenv("CLIENTM_GL_HUD_PASTE"))
        || "0".equals(System.getenv("CLIENTM_GL_FAST"));

    private static int maskProgram, pasteProgram, maskTexture, maskFbo, sizeLocation, gridLocation;
    private static int width, height, columns, rows;
    private static long maskOf;

    private GlHudPaste() {}

    // Any colour counts, not only alpha: glowing parts of the HUD can have none.
    private static final String MASK_VERT = "#version 400 core\n" + "void main() {\n"
        + "    vec2 c = vec2((gl_VertexID << 1) & 2, gl_VertexID & 2);\n"
        + "    gl_Position = vec4(c * 2.0 - 1.0, 0.0, 1.0);\n"
        + "}\n";
    private static final String MASK_FRAG = "#version 400 core\n" + "uniform sampler2D u_Hud;\n"
        + "out vec4 o_Color;\n"
        + "void main() {\n"
        + "    ivec2 origin = ivec2(gl_FragCoord.xy) * 32;\n"
        + "    ivec2 end = min(origin + 32, textureSize(u_Hud, 0));\n"
        + "    vec4 any = vec4(0.0);\n"
        + "    for (int y = origin.y; y < end.y; y++) for (int x = origin.x; x < end.x; x++)\n"
        + "        any = max(any, texelFetch(u_Hud, ivec2(x, y), 0));\n"
        + "    o_Color = vec4(dot(any, vec4(1.0)) > 0.0 ? 1.0 : 0.0);\n"
        + "}\n";
    private static final String PASTE_VERT = "#version 400 core\n" + "uniform sampler2D u_Mask;\n"
        + "uniform vec2 u_Size;\n"
        + "uniform int u_Columns;\n"
        + "out vec2 v_TexCoord;\n"
        + "const ivec2 corners[6] = ivec2[6](ivec2(0,0), ivec2(1,0), ivec2(1,1), ivec2(0,0), ivec2(1,1), ivec2(0,1));\n"
        + "void main() {\n"
        + "    int i = gl_VertexID / 6;\n"
        + "    ivec2 tile = ivec2(i % u_Columns, i / u_Columns);\n"
        + "    if (texelFetch(u_Mask, tile, 0).r < 0.5) {\n"
        + "        v_TexCoord = vec2(0.0);\n"
        + "        gl_Position = vec4(2.0, 2.0, 0.0, 1.0);\n"
        + "        return;\n"
        + "    }\n"
        + "    v_TexCoord = min(vec2(tile + corners[gl_VertexID % 6]) * 32.0 / u_Size, vec2(1.0));\n"
        + "    gl_Position = vec4(v_TexCoord * 2.0 - 1.0, 0.0, 1.0);\n"
        + "}\n";
    private static final String PASTE_FRAG = "#version 400 core\n" + "in vec2 v_TexCoord;\n"
        + "uniform sampler2D u_Texture;\n"
        + "uniform sampler2D u_Depth;\n"
        + "out vec4 o_Color;\n"
        + "void main() {\n"
        + "    o_Color = texture(u_Texture, v_TexCoord);\n"
        + "    gl_FragDepth = texture(u_Depth, v_TexCoord).r;\n"
        + "}\n";

    /**
     * In place of the paste's full-screen draw, with its OpenGL state set: HUD image on texture unit 0, its depth on
     * unit 1, an empty vertex array. The caller puts the state back afterwards.
     *
     * @param refresh changes whenever the HUD image has been drawn again
     * @return false when it did nothing, so the normal draw is needed
     */
    public static boolean draw(int w, int h, long refresh) {
        if (failed || !GlFastFrame.openGl()) return false;
        try {
            if (pasteProgram == 0) create();
            if (w != width || h != height) resize(w, h);
            if (refresh != maskOf) {
                maskOf = refresh;
                drawMask();
            }
            GL13.glActiveTexture(GL13.GL_TEXTURE2);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, maskTexture);
            GL13.glActiveTexture(GL13.GL_TEXTURE0);
            GL20.glUseProgram(pasteProgram);
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, columns * rows * 6);
            return true;
        } catch (Throwable t) {
            failed = true;
            ClientM.LOG.warn("The HUD is pasted over the whole screen: {}", t.toString());
            return false;
        }
    }

    private static void drawMask() {
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        OpenGlHelper.func_153171_g(GL30.GL_FRAMEBUFFER, maskFbo);
        GL11.glViewport(0, 0, columns, rows);
        GL20.glUseProgram(maskProgram);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
        Minecraft.getMinecraft()
            .getFramebuffer()
            .bindFramebuffer(true);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glEnable(GL11.GL_BLEND);
    }

    private static void resize(int w, int h) {
        if (maskTexture != 0) GL11.glDeleteTextures(maskTexture);
        if (maskFbo != 0) GL30.glDeleteFramebuffers(maskFbo);
        columns = (w + TILE - 1) / TILE;
        rows = (h + TILE - 1) / TILE;
        maskTexture = GL11.glGenTextures();
        GL13.glActiveTexture(GL13.GL_TEXTURE2);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, maskTexture);
        GL11.glTexImage2D(
            GL11.GL_TEXTURE_2D,
            0,
            GL30.GL_R8,
            columns,
            rows,
            0,
            GL11.GL_RED,
            GL11.GL_UNSIGNED_BYTE,
            (java.nio.ByteBuffer) null);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        maskFbo = GL30.glGenFramebuffers();
        OpenGlHelper.func_153171_g(GL30.GL_FRAMEBUFFER, maskFbo);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, maskTexture, 0);
        int status = GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER);
        Minecraft.getMinecraft()
            .getFramebuffer()
            .bindFramebuffer(true);
        if (status != GL30.GL_FRAMEBUFFER_COMPLETE) throw new IllegalStateException("mask image status " + status);
        GL20.glUseProgram(pasteProgram);
        GL20.glUniform2f(sizeLocation, w, h);
        GL20.glUniform1i(gridLocation, columns);
        width = w;
        height = h;
        maskOf = Long.MIN_VALUE;
    }

    private static void create() {
        maskProgram = program(MASK_VERT, MASK_FRAG);
        int paste = program(PASTE_VERT, PASTE_FRAG);
        sizeLocation = GL20.glGetUniformLocation(paste, "u_Size");
        gridLocation = GL20.glGetUniformLocation(paste, "u_Columns");
        GL20.glUseProgram(paste);
        GL20.glUniform1i(GL20.glGetUniformLocation(paste, "u_Texture"), 0);
        GL20.glUniform1i(GL20.glGetUniformLocation(paste, "u_Depth"), 1);
        GL20.glUniform1i(GL20.glGetUniformLocation(paste, "u_Mask"), 2);
        pasteProgram = paste;
    }

    private static int program(String vert, String frag) {
        int p = GL20.glCreateProgram();
        int vs = shader(GL20.GL_VERTEX_SHADER, vert), fs = shader(GL20.GL_FRAGMENT_SHADER, frag);
        GL20.glAttachShader(p, vs);
        GL20.glAttachShader(p, fs);
        GL20.glLinkProgram(p);
        if (GL20.glGetProgrami(p, GL20.GL_LINK_STATUS) == GL11.GL_FALSE)
            throw new IllegalStateException("link failed: " + GL20.glGetProgramInfoLog(p, 4096));
        GL20.glDeleteShader(vs);
        GL20.glDeleteShader(fs);
        return p;
    }

    private static int shader(int type, String source) {
        int s = GL20.glCreateShader(type);
        GL20.glShaderSource(s, source);
        GL20.glCompileShader(s);
        if (GL20.glGetShaderi(s, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE)
            throw new IllegalStateException("compile failed: " + GL20.glGetShaderInfoLog(s, 4096));
        return s;
    }
}
