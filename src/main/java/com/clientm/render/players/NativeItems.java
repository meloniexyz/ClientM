package com.clientm.render.players;

import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.renderer.texture.TextureUtil;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.IItemRenderer;
import net.minecraftforge.client.MinecraftForgeClient;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;
import org.lwjgl.opengl.GL33;

import com.clientm.ClientM;

/**
 * Held flat items (swords, tools, most items) for the native player renderer. Vanilla extrudes the item's icon into
 * a slab (front, back, and a strip along every pixel edge: 66 quads for a 16x16 icon) every time it is drawn, then
 * draws it twice more for the glint. Here that slab is built once per icon size and every held item is one instance
 * of it: one draw per atlas and size for all players' items, one more for all their glint.
 *
 * Each instance carries its full eye-space matrix, taken from the GL matrix stack after vanilla's own transforms, so
 * the item sits exactly where vanilla would put it.
 */
public final class NativeItems {

    private NativeItems() {}

    private static final int F = 24;
    private static final int STRIDE = F * 4;
    private static final int FIRST_INSTANCE_ATTRIB = 3;
    private static final int INSTANCE_ATTRIBS = 6;
    private static final float THICKNESS = 0.0625F;

    /** One extruded slab for icons of one size. */
    static final class Mesh {

        final int vbo, vertices;

        Mesh(int vbo, int vertices) {
            this.vbo = vbo;
            this.vertices = vertices;
        }
    }

    static final class Group {

        final ResourceLocation texture;
        final int iconW, iconH;
        float[] data = new float[F * 16];
        int count, base;

        Group(ResourceLocation texture, int iconW, int iconH) {
            this.texture = texture;
            this.iconW = iconW;
            this.iconH = iconH;
        }

        float[] reserve() {
            if ((count + 1) * F > data.length) {
                float[] grown = new float[data.length * 2];
                System.arraycopy(data, 0, grown, 0, count * F);
                data = grown;
            }
            return data;
        }
    }

    private static final Map<Long, Mesh> meshes = new HashMap<>();
    private static final Map<String, Group> groups = new HashMap<>();
    private static final List<Group> order = new ArrayList<>();
    /** Glint copies, grouped by icon size only (the glint texture is the same for all). */
    private static final Map<Long, Group> glintGroups = new HashMap<>();
    private static final List<Group> glintOrder = new ArrayList<>();
    private static int total;

    private static final FloatBuffer mv = BufferUtils.createFloatBuffer(16);

    // ------------------------------------------------------------------ gathering

    /**
     * True if vanilla would draw this held item as a flat extruded icon in one pass, the case handled here. Blocks,
     * custom renderers and multi-pass items (potions, leather, spawn eggs) stay with vanilla.
     */
    public static boolean handles(EntityLivingBase holder, ItemStack stack) {
        Item item = stack.getItem();
        if (item == null || item.requiresMultipleRenderPasses()) return false;
        if (MinecraftForgeClient.getItemRenderer(stack, IItemRenderer.ItemRenderType.EQUIPPED) != null) return false;
        Block block = Block.getBlockFromItem(item);
        if (block != null && block.getRenderBlockPass() != 0) return false;
        if (stack.getItemSpriteNumber() == 0 && item instanceof ItemBlock
            && block != null
            && RenderBlocks.renderItemIn3d(block.getRenderType())) return false;
        return holder.getItemIcon(stack, 0) != null;
    }

    /**
     * Queues the item at the current GL matrix, as ItemRenderer.renderItem would draw it from here (its own
     * translate, scale and turns are applied first, then undone).
     */
    public static void add(EntityLivingBase holder, ItemStack stack, int colour, float lightU, float lightV) {
        IIcon icon = holder.getItemIcon(stack, 0);
        TextureManager tm = Minecraft.getMinecraft()
            .getTextureManager();
        ResourceLocation atlas = tm.getResourceLocation(stack.getItemSpriteNumber());
        int w = icon.getIconWidth(), h = icon.getIconHeight();

        GL11.glPushMatrix();
        GL11.glTranslatef(0.0F, -0.3F, 0.0F);
        GL11.glScalef(1.5F, 1.5F, 1.5F);
        GL11.glRotatef(50.0F, 0.0F, 1.0F, 0.0F);
        GL11.glRotatef(335.0F, 0.0F, 0.0F, 1.0F);
        GL11.glTranslatef(-0.9375F, -0.0625F, 0.0F);
        mv.clear();
        GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, mv);
        GL11.glPopMatrix();

        float r = (colour >> 16 & 255) / 255.0F, g = (colour >> 8 & 255) / 255.0F, b = (colour & 255) / 255.0F;
        Group group = group(atlas, w, h);
        put(group, icon, r, g, b, lightU, lightV);
        if (stack.hasEffect(0) && !com.clientm.module.impl.GlintModule.hidden()) {
            put(glintGroup(w, h), icon, 1, 1, 1, lightU, lightV);
        }
    }

    private static Group group(ResourceLocation atlas, int w, int h) {
        String key = atlas + "#" + w + "x" + h;
        Group g = groups.get(key);
        if (g == null) {
            g = new Group(atlas, w, h);
            groups.put(key, g);
        }
        if (g.count == 0 && !order.contains(g)) order.add(g);
        return g;
    }

    private static Group glintGroup(int w, int h) {
        long key = (long) w << 32 | h;
        Group g = glintGroups.get(key);
        if (g == null) {
            g = new Group(NativePlayers.GLINT, w, h);
            glintGroups.put(key, g);
        }
        if (g.count == 0 && !glintOrder.contains(g)) glintOrder.add(g);
        return g;
    }

    /** Instance: 3 rows of the eye-space matrix (from GL's column-major), the icon's UV rectangle, colour, light. */
    private static void put(Group g, IIcon icon, float r, float gr, float b, float lu, float lv) {
        float[] a = g.reserve();
        int o = g.count * F;
        for (int row = 0; row < 3; row++) {
            a[o + row * 4] = mv.get(row);
            a[o + row * 4 + 1] = mv.get(4 + row);
            a[o + row * 4 + 2] = mv.get(8 + row);
            a[o + row * 4 + 3] = mv.get(12 + row);
        }
        a[o + 12] = icon.getMinU();
        a[o + 13] = icon.getMinV();
        a[o + 14] = icon.getMaxU() - icon.getMinU();
        a[o + 15] = icon.getMaxV() - icon.getMinV();
        a[o + 16] = r;
        a[o + 17] = gr;
        a[o + 18] = b;
        a[o + 19] = 1;
        a[o + 20] = lu;
        a[o + 21] = lv;
        a[o + 22] = 0;
        a[o + 23] = 0;
        g.count++;
        total++;
    }

    static boolean any() {
        return total > 0;
    }

    static void clearFrame() {
        for (Group g : order) g.count = 0;
        for (Group g : glintOrder) g.count = 0;
        order.clear();
        glintOrder.clear();
        total = 0;
    }

    // ------------------------------------------------------------------ mesh

    /**
     * ItemRenderer.renderItemIn2D's slab for a w x h icon, with texture coordinates relative to the icon (0..1; the
     * instance maps them into the atlas) and the glint's coordinates (vanilla draws the glint on a 256 x 256 slab
     * whose faces coincide with these; the depth test keeps only those).
     */
    private static Mesh mesh(int w, int h) {
        long key = (long) w << 32 | h;
        Mesh m = meshes.get(key);
        if (m != null) return m;
        int quads = 2 + 2 * w + 2 * h;
        FloatBuffer buf = BufferUtils.createFloatBuffer(quads * 6 * 12);
        // renderItemIn2D(u1 = maxU, v1 = minV, u2 = minU, v2 = maxV): relative to the icon that is (1, 0, 0, 1).
        float u1 = 1, v1 = 0, u2 = 0, v2 = 1, t = THICKNESS;
        quad(
            buf,
            0,
            0,
            1,
            new float[][] { { 0, 0, 0, u1, v2 }, { 1, 0, 0, u2, v2 }, { 1, 1, 0, u2, v1 }, { 0, 1, 0, u1, v1 } });
        quad(
            buf,
            0,
            0,
            -1,
            new float[][] { { 0, 1, -t, u1, v1 }, { 1, 1, -t, u2, v1 }, { 1, 0, -t, u2, v2 }, { 0, 0, -t, u1, v2 } });
        float f5 = 0.5F * (u1 - u2) / w;
        float f6 = 0.5F * (v2 - v1) / h;
        for (int k = 0; k < w; k++) {
            float f7 = (float) k / w;
            float f8 = u1 + (u2 - u1) * f7 - f5;
            quad(
                buf,
                -1,
                0,
                0,
                new float[][] { { f7, 0, -t, f8, v2 }, { f7, 0, 0, f8, v2 }, { f7, 1, 0, f8, v1 },
                    { f7, 1, -t, f8, v1 } });
        }
        for (int k = 0; k < w; k++) {
            float f7 = (float) k / w;
            float f8 = u1 + (u2 - u1) * f7 - f5;
            float f9 = f7 + 1.0F / w;
            quad(
                buf,
                1,
                0,
                0,
                new float[][] { { f9, 1, -t, f8, v1 }, { f9, 1, 0, f8, v1 }, { f9, 0, 0, f8, v2 },
                    { f9, 0, -t, f8, v2 } });
        }
        for (int k = 0; k < h; k++) {
            float f7 = (float) k / h;
            float f8 = v2 + (v1 - v2) * f7 - f6;
            float f9 = f7 + 1.0F / h;
            quad(
                buf,
                0,
                1,
                0,
                new float[][] { { 0, f9, 0, u1, f8 }, { 1, f9, 0, u2, f8 }, { 1, f9, -t, u2, f8 },
                    { 0, f9, -t, u1, f8 } });
        }
        for (int k = 0; k < h; k++) {
            float f7 = (float) k / h;
            float f8 = v2 + (v1 - v2) * f7 - f6;
            quad(
                buf,
                0,
                -1,
                0,
                new float[][] { { 1, f7, 0, u2, f8 }, { 0, f7, 0, u1, f8 }, { 0, f7, -t, u1, f8 },
                    { 1, f7, -t, u2, f8 } });
        }
        buf.flip();
        int prev = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
        int vbo = GL15.glGenBuffers();
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, buf, GL15.GL_STATIC_DRAW);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, prev);
        m = new Mesh(vbo, quads * 6);
        meshes.put(key, m);
        return m;
    }

    /** Two triangles; each vertex { x y z 0 } { u v glintU glintV } { normal 0 }. Glint: u = x, v = 1 - y. */
    private static void quad(FloatBuffer buf, float nx, float ny, float nz, float[][] v) {
        for (int i : new int[] { 0, 1, 2, 0, 2, 3 }) {
            float[] p = v[i];
            buf.put(p[0])
                .put(p[1])
                .put(p[2])
                .put(0);
            buf.put(p[3])
                .put(p[4])
                .put(p[0])
                .put(1 - p[1]);
            buf.put(nx)
                .put(ny)
                .put(nz)
                .put(0);
        }
    }

    // ------------------------------------------------------------------ GL

    private static int program, vao, instanceVbo;
    private static int uProj, uMode, uGlintColor, uGlintShift, uL0, uL1, uFogMode, uFogParams, uFogColor;
    private static boolean failed;
    private static FloatBuffer upload = BufferUtils.createFloatBuffer(F * 64);

    private static final String VERT = "#version 330 core\n" + "layout(location = 0) in vec4 a_Pos;\n"
        + "layout(location = 1) in vec4 a_Uv;\n"
        + "layout(location = 2) in vec4 a_Normal;\n"
        + "layout(location = 3) in vec4 a_Row0;\n"
        + "layout(location = 4) in vec4 a_Row1;\n"
        + "layout(location = 5) in vec4 a_Row2;\n"
        + "layout(location = 6) in vec4 a_UvRect;\n"
        + "layout(location = 7) in vec4 a_Color;\n"
        + "layout(location = 8) in vec4 a_Light;\n"
        + "uniform mat4 u_Proj;\n"
        + "uniform vec3 u_L0;\n"
        + "uniform vec3 u_L1;\n"
        + "uniform vec2 u_GlintShift;\n"
        + "out vec2 v_Uv;\n"
        + "out vec2 v_Glint0;\n"
        + "out vec2 v_Glint1;\n"
        + "out vec2 v_LightUv;\n"
        + "out vec4 v_Color;\n"
        + "out vec4 v_Overlay;\n"
        + "out float v_Lit;\n"
        + "out float v_FogCoord;\n"
        + "invariant gl_Position;\n"
        + "vec2 turn(vec2 p, float deg) { float a = radians(deg); return vec2(p.x * cos(a) - p.y * sin(a), p.x * sin(a) + p.y * cos(a)); }\n"
        + "void main() {\n"
        + "  vec4 p = vec4(a_Pos.xyz, 1.0);\n"
        + "  vec3 eye = vec3(dot(a_Row0, p), dot(a_Row1, p), dot(a_Row2, p));\n"
        + "  gl_Position = u_Proj * vec4(eye, 1.0);\n"
        + "  v_FogCoord = abs(eye.z);\n"
        + "  vec3 n = normalize(vec3(dot(a_Row0.xyz, a_Normal.xyz), dot(a_Row1.xyz, a_Normal.xyz), dot(a_Row2.xyz, a_Normal.xyz)));\n"
        + "  v_Lit = min(1.0, 0.4 + 0.6 * max(dot(n, u_L0), 0.0) + 0.6 * max(dot(n, u_L1), 0.0));\n"
        + "  v_Color = a_Color;\n"
        + "  v_Overlay = vec4(0.0);\n"
        + "  v_Uv = a_UvRect.xy + a_Uv.xy * a_UvRect.zw;\n"
        + "  v_Glint0 = 0.125 * (turn(a_Uv.zw, -50.0) + vec2(u_GlintShift.x, 0.0));\n"
        + "  v_Glint1 = 0.125 * (turn(a_Uv.zw, 10.0) - vec2(u_GlintShift.y, 0.0));\n"
        + "  v_LightUv = (a_Light.xy + 8.0) / 256.0;\n"
        + "}\n";

    private static boolean init() {
        if (program != 0) return true;
        if (failed) return false;
        try {
            int p = NativePlayers.link(VERT);
            uProj = GL20.glGetUniformLocation(p, "u_Proj");
            uMode = GL20.glGetUniformLocation(p, "u_Mode");
            uGlintColor = GL20.glGetUniformLocation(p, "u_GlintColor");
            uGlintShift = GL20.glGetUniformLocation(p, "u_GlintShift");
            uL0 = GL20.glGetUniformLocation(p, "u_L0");
            uL1 = GL20.glGetUniformLocation(p, "u_L1");
            uFogMode = GL20.glGetUniformLocation(p, "u_FogMode");
            uFogParams = GL20.glGetUniformLocation(p, "u_FogParams");
            uFogColor = GL20.glGetUniformLocation(p, "u_FogColor");
            int v = GL30.glGenVertexArrays();
            GL30.glBindVertexArray(v);
            int ib = GL15.glGenBuffers();
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, ib);
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER, (long) STRIDE * 16, GL15.GL_STREAM_DRAW);
            for (int i = 0; i < 3; i++) GL20.glEnableVertexAttribArray(i);
            for (int i = 0; i < INSTANCE_ATTRIBS; i++) {
                int loc = FIRST_INSTANCE_ATTRIB + i;
                GL20.glEnableVertexAttribArray(loc);
                GL20.glVertexAttribPointer(loc, 4, GL11.GL_FLOAT, false, STRIDE, i * 16L);
                GL33.glVertexAttribDivisor(loc, 1);
            }
            program = p;
            vao = v;
            instanceVbo = ib;
            return true;
        } catch (Throwable t) {
            failed = true;
            ClientM.LOG.warn("Native held items are not available: {}", t.toString());
            return false;
        }
    }

    /**
     * Draws the queued items. Called by NativePlayers inside its own state setup (depth, cull, blend off, unit 1 =
     * lightmap); view: the camera matrix, for turning the fixed light directions into eye space.
     */
    static void draw(FloatBuffer view, FloatBuffer proj, float fogMode, float fs, float fe, float fd, float fr,
        float fg, float fb, float[] glintRgb) {
        if (total == 0 || !init()) return;
        upload.clear();
        if (upload.capacity() < total * F) upload = BufferUtils.createFloatBuffer(total * F * 2);
        int base = 0;
        for (Group g : order) {
            g.base = base;
            upload.put(g.data, 0, g.count * F);
            base += g.count;
        }
        for (Group g : glintOrder) {
            g.base = base;
            upload.put(g.data, 0, g.count * F);
            base += g.count;
        }
        upload.flip();

        GL20.glUseProgram(program);
        GL30.glBindVertexArray(vao);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, instanceVbo);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, upload, GL15.GL_STREAM_DRAW);
        GL20.glUniformMatrix4(uProj, false, proj);
        light(view, 0.16169041F, 0.80845207F, -0.56591645F, uL0);
        light(view, -0.16169041F, 0.80845207F, 0.56591645F, uL1);
        GL20.glUniform1f(uFogMode, fogMode);
        GL20.glUniform4f(uFogParams, fs, fe, fd, 0);
        GL20.glUniform4f(uFogColor, fr, fg, fb, 1);
        GL20.glUniform1f(uMode, 0);

        TextureManager tm = Minecraft.getMinecraft()
            .getTextureManager();
        for (Group g : order) {
            tm.bindTexture(g.texture);
            TextureUtil.func_152777_a(false, false, 1.0F);
            drawGroup(g);
            TextureUtil.func_147945_b();
        }
        if (!glintOrder.isEmpty()) {
            long now = Minecraft.getSystemTime();
            GL20.glUniform2f(uGlintShift, (now % 3000L) / 3000.0F * 8.0F, (now % 4873L) / 4873.0F * 8.0F);
            GL20.glUniform3f(uGlintColor, glintRgb[0], glintRgb[1], glintRgb[2]);
            GL20.glUniform1f(uMode, 1);
            tm.bindTexture(NativePlayers.GLINT);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_ONE, GL11.GL_ONE);
            GL11.glDepthFunc(GL11.GL_EQUAL);
            GL11.glDepthMask(false);
            for (Group g : glintOrder) drawGroup(g);
            GL11.glDisable(GL11.GL_BLEND);
            GL11.glDepthFunc(GL11.GL_LEQUAL);
            GL11.glDepthMask(true);
        }
    }

    private static void drawGroup(Group g) {
        if (g.count == 0) return;
        Mesh m = mesh(g.iconW, g.iconH);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, m.vbo);
        for (int i = 0; i < 3; i++) GL20.glVertexAttribPointer(i, 4, GL11.GL_FLOAT, false, 48, i * 16L);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, instanceVbo);
        long start = (long) g.base * STRIDE;
        for (int i = 0; i < INSTANCE_ATTRIBS; i++) {
            GL20.glVertexAttribPointer(FIRST_INSTANCE_ATTRIB + i, 4, GL11.GL_FLOAT, false, STRIDE, start + i * 16L);
        }
        GL31.glDrawArraysInstanced(GL11.GL_TRIANGLES, 0, m.vertices, g.count);
    }

    /** A fixed world-space light direction turned into eye space by the camera's rotation (column-major matrix). */
    private static void light(FloatBuffer v, float x, float y, float z, int location) {
        float ex = v.get(0) * x + v.get(4) * y + v.get(8) * z;
        float ey = v.get(1) * x + v.get(5) * y + v.get(9) * z;
        float ez = v.get(2) * x + v.get(6) * y + v.get(10) * z;
        float len = (float) Math.sqrt(ex * ex + ey * ey + ez * ez);
        GL20.glUniform3f(location, ex / len, ey / len, ez / len);
    }
}
