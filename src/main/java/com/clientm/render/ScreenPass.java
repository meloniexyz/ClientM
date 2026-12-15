package com.clientm.render;

import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.shader.Framebuffer;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import com.clientm.module.impl.RenderScaleModule;

/**
 * Full-screen shader passes for the picture effects (motion blur, colour saturation): images to draw into, small
 * shader programs, and a draw that puts the game's OpenGL state back afterwards.
 *
 * A fragment shader is written once for both game versions: it reads images with TEX(), finds its place on the screen
 * with UV (0 to 1) and writes o_Color. UV comes from the vertex shader, not from gl_FragCoord, which counts the rows
 * from the top on Vulkan.
 */
public final class ScreenPass {

    private ScreenPass() {}

    // #if MC189
    // $$ private static final String VERT = "#version 120\nvarying vec2 v_UV;\n"
    // $$ + "void main() { v_UV = gl_Vertex.xy * 0.5 + 0.5; gl_Position = gl_Vertex; }\n";
    // $$ private static final String HEAD = "#version 120\n#define TEX texture2D\n#define o_Color gl_FragColor\n"
    // $$ + "varying vec2 v_UV;\n";
    // #else
    private static final String VERT = "#version 330 core\nout vec2 v_UV;\nvoid main() {\n"
        + "    vec2 c = vec2((gl_VertexID << 1) & 2, gl_VertexID & 2);\n"
        + "    v_UV = c;\n"
        + "    gl_Position = vec4(c * 2.0 - 1.0, 0.0, 1.0);\n"
        + "}\n";
    private static final String HEAD = "#version 330 core\n#define TEX texture\n"
        + "in vec2 v_UV;\nout vec4 o_Color;\n";
    private static int vao, prevVao;
    // #endif

    private static int prevProgram, prevUnit;
    private static final int[] prevTextures = new int[3];

    /** An image the size of the screen that can be drawn into and read from. */
    public static final class Image {

        private final boolean precise;
        public int texture, fbo, width, height;

        /** precise: 16-bit float colours, for images that are blended over and over. */
        public Image(boolean precise) {
            this.precise = precise;
        }

        /** Makes the image this size. True when it was made new, so what it held is gone. */
        public boolean size(int w, int h) {
            if (fbo != 0 && w == width && h == height) return false;
            release();
            width = w;
            height = h;
            int boundTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            texture = GL11.glGenTextures();
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, 0);
            GL11.glTexImage2D(
                GL11.GL_TEXTURE_2D,
                0,
                precise ? GL30.GL_RGBA16F : GL11.GL_RGBA8,
                w,
                h,
                0,
                GL11.GL_RGBA,
                precise ? GL11.GL_FLOAT : GL11.GL_UNSIGNED_BYTE,
                (java.nio.ByteBuffer) null);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, boundTexture);
            fbo = GL30.glGenFramebuffers();
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo);
            GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, texture, 0);
            int status = GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER);
            if (status != GL30.GL_FRAMEBUFFER_COMPLETE)
                throw new IllegalStateException("image " + w + "x" + h + " status " + status);
            return true;
        }

        /**
         * Copies the picture drawn so far into this image (a framebuffer blit, which keeps the right row order on any
         * backend). The game's picture is bound again afterwards.
         */
        public void copy(Framebuffer from) {
            size(from.framebufferWidth, from.framebufferHeight);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, from.framebufferObject);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, fbo);
            GL30.glBlitFramebuffer(0, 0, width, height, 0, 0, width, height, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
            from.bindFramebuffer(false);
        }

        public void release() {
            if (fbo != 0) GL30.glDeleteFramebuffers(fbo);
            if (texture != 0) GL11.glDeleteTextures(texture);
            fbo = texture = width = height = 0;
        }
    }

    /**
     * The image the world is being drawn into right now (the smaller one under Render Scale), or null when there is
     * none that can be read.
     */
    public static Framebuffer target() {
        if (!OpenGlHelper.isFramebufferEnabled()) return null;
        Framebuffer fb = RenderScaleModule.worldTarget();
        return fb == null || fb.framebufferObject <= 0 ? null : fb;
    }

    /** True with a shader pack on: it draws the hand in its own pipeline, so effects may only run after the world. */
    public static boolean shaderPack() {
        // #if MC189
        // $$ return com.kangetsulyrics.lyrics.ShaderCompat.shaderPackOn();
        // #else
        return GlFastFrame.shaderPack();
        // #endif
    }

    /** Compiles a program. The images it reads are the samplers named here, on texture units 0, 1 and 2. */
    public static int program(String fragment, String... samplers) {
        int vs = shader(GL20.GL_VERTEX_SHADER, VERT);
        int fs = shader(GL20.GL_FRAGMENT_SHADER, HEAD + "uniform vec2 u_Size;\n#define UV v_UV\n" + fragment);
        int p = GL20.glCreateProgram();
        GL20.glAttachShader(p, vs);
        GL20.glAttachShader(p, fs);
        GL20.glLinkProgram(p);
        if (GL20.glGetProgrami(p, GL20.GL_LINK_STATUS) == GL11.GL_FALSE)
            throw new IllegalStateException("link failed: " + GL20.glGetProgramInfoLog(p, 4096));
        GL20.glDeleteShader(vs);
        GL20.glDeleteShader(fs);
        int prev = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        GL20.glUseProgram(p);
        for (int i = 0; i < samplers.length; i++) GL20.glUniform1i(GL20.glGetUniformLocation(p, samplers[i]), i);
        GL20.glUseProgram(prev);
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

    /**
     * Starts one or more draws: remembers the game's OpenGL state and selects the program, whose uniforms can be set
     * from here on. Every begin needs its end, also after an error.
     */
    public static void begin(int program) {
        prevProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        prevUnit = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        for (int i = 2; i >= 0; i--) {
            GL13.glActiveTexture(GL13.GL_TEXTURE0 + i);
            prevTextures[i] = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        }
        GL11.glPushAttrib(
            GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_VIEWPORT_BIT);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDepthMask(false);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glDisable(GL11.GL_BLEND);
        // #if MC189
        // #else
        prevVao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        if (vao == 0) vao = GL30.glGenVertexArrays();
        GL30.glBindVertexArray(vao);
        // #endif
        GL20.glUseProgram(program);
    }

    /** Draws into one of our own images, reading the given textures. */
    public static void draw(int program, Image into, int... textures) {
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, into.fbo);
        GL11.glColorMask(true, true, true, true);
        draw(program, into.width, into.height, textures);
    }

    /** Draws over the game's picture, reading the given textures. The picture's alpha is left as it is. */
    public static void draw(int program, Framebuffer into, int... textures) {
        into.bindFramebuffer(false);
        GL11.glColorMask(true, true, true, false);
        draw(program, into.framebufferWidth, into.framebufferHeight, textures);
    }

    private static void draw(int program, int w, int h, int[] textures) {
        for (int i = textures.length - 1; i >= 0; i--) {
            GL13.glActiveTexture(GL13.GL_TEXTURE0 + i);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, textures[i]);
        }
        GL11.glViewport(0, 0, w, h);
        GL20.glUniform2f(GL20.glGetUniformLocation(program, "u_Size"), w, h);
        // #if MC189
        // $$ GL11.glBegin(GL11.GL_TRIANGLES);
        // $$ GL11.glVertex2f(-1f, -1f);
        // $$ GL11.glVertex2f(3f, -1f);
        // $$ GL11.glVertex2f(-1f, 3f);
        // $$ GL11.glEnd();
        // #else
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
        // #endif
    }

    /** Puts the game's OpenGL state back and goes on drawing into its picture. */
    public static void end(Framebuffer game) {
        GL20.glUseProgram(prevProgram);
        // #if MC189
        // #else
        GL30.glBindVertexArray(prevVao);
        // #endif
        for (int i = 2; i >= 0; i--) {
            GL13.glActiveTexture(GL13.GL_TEXTURE0 + i);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTextures[i]);
        }
        GL13.glActiveTexture(prevUnit);
        GL11.glPopAttrib();
        game.bindFramebuffer(true);
    }
}
