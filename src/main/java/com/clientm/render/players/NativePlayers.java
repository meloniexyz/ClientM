package com.clientm.render.players;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelBox;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.model.PositionTextureVertex;
import net.minecraft.client.model.TexturedQuad;
import net.minecraft.client.renderer.entity.RenderPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;
import org.lwjgl.opengl.GL33;

import com.clientm.ClientM;
import com.clientm.mixins.AccessorEntityRenderer_Lightmap;
import com.clientm.mixins.AccessorModelBox;
import com.clientm.module.impl.GlintModule;
import com.clientm.module.impl.HitColourModule;

/**
 * Draws players' bodies and armour as GPU instances: every box of the model (a head, an arm, a chestplate piece) is
 * one instance of a unit cube, carrying its own transform, texture area and light. The whole crowd is drawn with one
 * draw per texture plus one for all enchantment glint, at the end of the world's entity pass.
 *
 * The per-player work left on the CPU is the pose (vanilla's own setRotationAngles) and a few matrix products;
 * vanilla's model walk, its per-part matrix calls and Angelica's per-part batching are skipped. Held items, stuck
 * arrows and the nametag still take the normal path (see MixinRendererLivingEntity_NativePlayers).
 *
 * Shading follows the fixed-function pipeline the game uses for entities: two directional lights (0.6 each) plus 0.4
 * ambient, the lightmap, alpha test at 0.1, fog, the hurt flash and the two-layer glint.
 */
public final class NativePlayers {

    private NativePlayers() {}

    /** Floats per instance: 10 vec4 attributes. */
    private static final int F = 40;
    private static final int STRIDE = F * 4;
    private static final int FIRST_INSTANCE_ATTRIB = 3;
    private static final int INSTANCE_ATTRIBS = 10;
    private static final float S = 0.0625F;

    public static final ResourceLocation GLINT = new ResourceLocation("textures/misc/enchanted_item_glint.png");

    private static boolean accepting;
    private static boolean broken;
    private static boolean failedInit;
    private static boolean loggedActive;

    /** One texture's instances for this frame. */
    static final class Group {

        final ResourceLocation texture;
        BoxOpacity.Entry opacity;
        float[] data = new float[F * 32];
        int count;
        int base;

        Group(ResourceLocation texture) {
            this.texture = texture;
        }

        float[] reserve() {
            int need = (count + 1) * F;
            if (need > data.length) {
                float[] grown = new float[data.length * 2];
                System.arraycopy(data, 0, grown, 0, count * F);
                data = grown;
            }
            return data;
        }
    }

    private static final Map<ResourceLocation, Group> groups = new HashMap<>();
    /** Groups in first-use order: leather's tinted base is drawn before its overlay. */
    private static final List<Group> order = new ArrayList<>();
    private static final Group glint = new Group(GLINT);
    private static int total;

    // ------------------------------------------------------------------ frame

    /** Start of the world's entity pass. */
    public static void begin(boolean wanted, int pass) {
        accepting = false;
        if (!wanted || broken || failedInit || pass != 0) return;
        // A shader pack has its own entity programs bound; leave players to it.
        if (GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM) != 0) return;
        accepting = true;
    }

    /** True while players drawn now can be taken over. */
    public static boolean accepting() {
        return accepting;
    }

    /** A player could not be finished here; switch the native path off for the rest of the session. */
    public static void fail(Throwable t) {
        if (!broken) ClientM.LOG.warn("Native player rendering switched off after an error", t);
        broken = true;
        accepting = false;
        clearFrame();
    }

    private static void clearFrame() {
        NativeItems.clearFrame();
        for (Group g : order) g.count = 0;
        order.clear();
        BoxOpacity.nextFrame();
        glint.count = 0;
        total = 0;
    }

    /** The same texture objects come back every frame, so they are looked up by identity before equality. */
    private static final Map<ResourceLocation, Group> groupsByInstance = new IdentityHashMap<>();

    static Group group(ResourceLocation texture) {
        Group g = groupsByInstance.get(texture);
        if (g == null) {
            g = groups.get(texture);
            if (g == null) {
                if (groups.size() > 512) groups.clear();
                g = new Group(texture);
                groups.put(texture, g);
            }
            if (groupsByInstance.size() > 1024) groupsByInstance.clear();
            groupsByInstance.put(texture, g);
        }
        if (g.count == 0 && !order.contains(g)) order.add(g);
        return g;
    }

    // ------------------------------------------------------------------ boxes

    /** What the shader needs about one ModelBox, read once from vanilla's own quads. */
    private static int nextBoxId;

    static final class BoxInfo {

        /** Small and unique, for per-texture tables in {@link BoxOpacity}. */
        final int id = nextBoxId++;

        float minX, minY, minZ, sizeX, sizeY, sizeZ;
        float u0, v0, invTexW, invTexH, w, h, d;
        boolean mirror;
        /** Each face's texture rectangle (min u, min v, max u, max v, 0-1), for {@link BoxOpacity}. */
        final float[] faceUv = new float[24];
        /** Has depth in every direction: a flat box's two sides are the same face and both can be seen. */
        boolean closed;
    }

    private static final Map<ModelBox, BoxInfo> boxes = new IdentityHashMap<>();
    private static boolean loggedMismatch;

    static BoxInfo box(ModelRenderer part, ModelBox box) {
        BoxInfo b = boxes.get(box);
        if (b != null) return b;
        b = new BoxInfo();
        TexturedQuad[] quads = ((AccessorModelBox) box).clientm$getQuadList();
        float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, minZ = Float.MAX_VALUE;
        float maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE, maxZ = -Float.MAX_VALUE;
        for (TexturedQuad q : quads) for (PositionTextureVertex v : q.vertexPositions) {
            float x = (float) v.vector3D.xCoord, y = (float) v.vector3D.yCoord, z = (float) v.vector3D.zCoord;
            minX = Math.min(minX, x);
            minY = Math.min(minY, y);
            minZ = Math.min(minZ, z);
            maxX = Math.max(maxX, x);
            maxY = Math.max(maxY, y);
            maxZ = Math.max(maxZ, z);
        }
        b.minX = minX;
        b.minY = minY;
        b.minZ = minZ;
        b.sizeX = maxX - minX;
        b.sizeY = maxY - minY;
        b.sizeZ = maxZ - minZ;
        b.mirror = part.mirror;
        b.closed = b.sizeX > 1e-4F && b.sizeY > 1e-4F && b.sizeZ > 1e-4F;
        for (int f = 0; f < 6; f++) {
            float u0 = Float.MAX_VALUE, v0 = Float.MAX_VALUE, u1 = -Float.MAX_VALUE, v1 = -Float.MAX_VALUE;
            for (PositionTextureVertex v : quads[f].vertexPositions) {
                u0 = Math.min(u0, v.texturePositionX);
                v0 = Math.min(v0, v.texturePositionY);
                u1 = Math.max(u1, v.texturePositionX);
                v1 = Math.max(v1, v.texturePositionY);
            }
            b.faceUv[f * 4] = u0;
            b.faceUv[f * 4 + 1] = v0;
            b.faceUv[f * 4 + 2] = u1;
            b.faceUv[f * 4 + 3] = v1;
        }
        b.invTexW = 1F / part.textureWidth;
        b.invTexH = 1F / part.textureHeight;
        b.w = box.posX2 - box.posX1;
        b.h = box.posY2 - box.posY1;
        b.d = box.posZ2 - box.posZ1;
        // flipFace (mirrored boxes) reverses each quad's vertices: vanilla's vertex 1 is then at index 2.
        int second = b.mirror ? 2 : 1;
        b.u0 = Math.round(quads[1].vertexPositions[second].texturePositionX * part.textureWidth);
        b.v0 = Math.round(quads[2].vertexPositions[second].texturePositionY * part.textureHeight);
        check(b, quads, part);
        boxes.put(box, b);
        return b;
    }

    /** Rebuilds the box the way the shader does and compares it with vanilla's quads (logged once if they differ). */
    private static void check(BoxInfo b, TexturedQuad[] quads, ModelRenderer part) {
        if (loggedMismatch) return;
        for (int f = 0; f < 6; f++) {
            TexturedQuad q = quads[f];
            for (int k = 0; k < 4; k++) {
                // flipFace reversed the order; map back to vanilla's original vertex k.
                PositionTextureVertex v = q.vertexPositions[b.mirror ? 3 - k : k];
                int c = FACE_CORNERS[f][k];
                float cx = (c & 1) != 0 ? 1 : 0, cy = (c & 2) != 0 ? 1 : 0, cz = (c & 4) != 0 ? 1 : 0;
                if (b.mirror) cx = 1 - cx;
                float px = b.minX + cx * b.sizeX, py = b.minY + cy * b.sizeY, pz = b.minZ + cz * b.sizeZ;
                float[] coef = uvCoef(f, k);
                float u = (b.u0 + coef[0] * b.w + coef[1] * b.d) * b.invTexW;
                float vv = (b.v0 + coef[2] * b.h + coef[3] * b.d) * b.invTexH;
                if (Math.abs(px - v.vector3D.xCoord) > 1e-3 || Math.abs(py - v.vector3D.yCoord) > 1e-3
                    || Math.abs(pz - v.vector3D.zCoord) > 1e-3
                    || Math.abs(u - v.texturePositionX) > 1e-4
                    || Math.abs(vv - v.texturePositionY) > 1e-4) {
                    loggedMismatch = true;
                    ClientM.LOG.warn(
                        "Native players: box rebuild differs from vanilla (face {} vertex {}: {},{},{} uv {},{} vs {} uv {},{}) in {}",
                        f,
                        k,
                        px,
                        py,
                        pz,
                        u,
                        vv,
                        v.vector3D,
                        v.texturePositionX,
                        v.texturePositionY,
                        part.boxName);
                    return;
                }
            }
        }
    }

    // ------------------------------------------------------------------ instances

    /**
     * Adds every box of a part. matrix: 12 floats (3 rows of an affine transform) from the part's model units to
     * positions relative to the camera, as vanilla's GL matrix would be for this part (its 1/16 scale included).
     */
    static void addPart(Group g, ModelRenderer part, float[] matrix, float r, float gr, float bl, float[] overlay,
        float lightU, float lightV, float glintTime, boolean withGlint) {
        if (part.cubeList == null) return;
        for (int i = 0, n = part.cubeList.size(); i < n; i++) {
            BoxInfo b = box(part, (ModelBox) part.cubeList.get(i));
            boolean cull = BoxOpacity.opaque(g, b);
            put(g, b, matrix, r, gr, bl, overlay, lightU, lightV, glintTime, cull);
            if (withGlint) put(glint, b, matrix, 1, 1, 1, overlay, lightU, lightV, glintTime, cull);
        }
    }

    private static void put(Group g, BoxInfo b, float[] m, float r, float gr, float bl, float[] overlay, float lightU,
        float lightV, float glintTime, boolean cull) {
        float[] a = g.reserve();
        int o = g.count * F;
        System.arraycopy(m, 0, a, o, 12);
        a[o + 12] = b.minX;
        a[o + 13] = b.minY;
        a[o + 14] = b.minZ;
        a[o + 15] = b.mirror ? 1 : 0;
        a[o + 16] = b.sizeX;
        a[o + 17] = b.sizeY;
        a[o + 18] = b.sizeZ;
        a[o + 19] = cull && !NO_CULL ? 1 : 0;
        a[o + 20] = b.u0;
        a[o + 21] = b.v0;
        a[o + 22] = b.invTexW;
        a[o + 23] = b.invTexH;
        a[o + 24] = b.w;
        a[o + 25] = b.h;
        a[o + 26] = b.d;
        a[o + 27] = glintTime;
        a[o + 28] = r;
        a[o + 29] = gr;
        a[o + 30] = bl;
        a[o + 31] = 1;
        a[o + 32] = overlay[0];
        a[o + 33] = overlay[1];
        a[o + 34] = overlay[2];
        a[o + 35] = overlay[3];
        a[o + 36] = lightU;
        a[o + 37] = lightV;
        a[o + 38] = 0;
        a[o + 39] = 0;
        g.count++;
        total++;
    }

    // ------------------------------------------------------------------ players

    private static final float[] entity = new float[12];
    private static final float[][] partMats = new float[7][12];
    private static final float[] local = new float[12];
    private static final float[] overlay = new float[4];
    private static final float[] noOverlay = new float[4];

    /** Visible armour parts per slot (0 helmet .. 3 boots), as indices into {@link #parts}. */
    private static final int[][] SLOT_PARTS = { { 0, 1 }, { 2, 3, 4 }, { 2, 5, 6 }, { 5, 6 } };

    static ModelRenderer[] parts(ModelBiped m, ModelRenderer[] out) {
        out[0] = m.bipedHead;
        out[1] = m.bipedHeadwear;
        out[2] = m.bipedBody;
        out[3] = m.bipedRightArm;
        out[4] = m.bipedLeftArm;
        out[5] = m.bipedRightLeg;
        out[6] = m.bipedLeftLeg;
        return out;
    }

    private static final ModelRenderer[] mainParts = new ModelRenderer[7];
    private static final ModelRenderer[] armourParts = new ModelRenderer[7];

    /**
     * Whether this player can be drawn here: a plain player model, nothing on it that only vanilla's path draws
     * (ears, a block or skull on the head, a custom armour model).
     */
    public static boolean eligible(RenderPlayer renderer, AbstractClientPlayer p) {
        if (p.isInvisible() || p.isPlayerSleeping() || p.isRiding() || p.deathTime > 0 || p.isChild()) return false;
        // A mod listening there may hide the cape, and only vanilla's path asks it.
        if (EventGate.specialsPre && p.func_152122_n()) return false;
        if ("deadmau5".equals(p.getCommandSenderName())) return false;
        for (int slot = 0; slot < 4; slot++) {
            ItemStack stack = p.inventory.armorItemInSlot(3 - slot);
            if (stack == null) continue;
            Item item = stack.getItem();
            if (!(item instanceof ItemArmor)) {
                if (slot == 0) return false; // pumpkin, skull or block on the head
                continue;
            }
            if (item.getArmorModel(p, stack, slot) != null) return false;
        }
        return true;
    }

    /**
     * Queues the player's body and armour. The model's pose must already be set (setRotationAngles) for this frame;
     * the matrix is left in {@link #entityMatrix()} for the held item and arrows.
     */
    public static void addPlayer(RenderPlayer renderer, AbstractClientPlayer p, double x, double y, double z,
        float bodyYaw, float partialTicks) {
        entityMatrix(x, y, z, bodyYaw, entity);
        ModelBiped main = renderer.modelBipedMain;
        parts(main, mainParts);
        for (int i = 0; i < 7; i++) {
            partMatrix(mainParts[i], local);
            mul(entity, local, partMats[i]);
        }
        // As RenderManager.renderEntityStatic works it out (Angelica keeps the GL-side value to itself).
        int light = p.isBurning() ? 15728880 : p.getBrightnessForRender(partialTicks);
        float lu = light % 65536, lv = light / 65536;
        float[] flash = noOverlay;
        if (p.hurtTime > 0) {
            HitColourModule.flash(p.getBrightness(partialTicks), overlay);
            flash = overlay;
        }

        Group skin = group(p.getLocationSkin());
        for (int i = 0; i < 7; i++) {
            ModelRenderer part = mainParts[i];
            if (part.isHidden || !part.showModel) continue;
            addPart(skin, part, partMats[i], 1, 1, 1, flash, lu, lv, 0, false);
        }

        ResourceLocation cape = p.getHideCape() ? null : p.getLocationCape();
        if (cape != null) {
            capeMatrix(p, bodyYaw, partialTicks, capeMat);
            ModelRenderer cloak = main.bipedCloak;
            partMatrix(cloak, local);
            mul(capeMat, local, cloakMat);
            // No red flash: vanilla draws the cape without it.
            addPart(group(cape), cloak, cloakMat, 1, 1, 1, noOverlay, lu, lv, 0, false);
        }

        boolean glintShown = !GlintModule.hidden();
        float glintTime = p.ticksExisted + partialTicks;
        for (int slot = 0; slot < 4; slot++) {
            ItemStack stack = p.inventory.armorItemInSlot(3 - slot);
            if (stack == null || !(stack.getItem() instanceof ItemArmor)) continue;
            ItemArmor armour = (ItemArmor) stack.getItem();
            ModelBiped model = slot == 2 ? renderer.modelArmor : renderer.modelArmorChestplate;
            parts(model, armourParts);
            int colour = armour.getColor(stack);
            float r = 1, g = 1, b = 1;
            if (colour != -1) {
                r = (colour >> 16 & 255) / 255.0F;
                g = (colour >> 8 & 255) / 255.0F;
                b = (colour & 255) / 255.0F;
            }
            boolean enchanted = glintShown && stack.isItemEnchanted();
            Group base = group(ArmourTextures.get(p, stack, armour, slot, null));
            Group over = colour != -1 ? group(ArmourTextures.get(p, stack, armour, slot, "overlay")) : null;
            for (int i : SLOT_PARTS[slot]) {
                ModelRenderer part = armourParts[i];
                addPart(base, part, partMats[i], r, g, b, flash, lu, lv, glintTime, enchanted && over == null);
                if (over != null) addPart(over, part, partMats[i], 1, 1, 1, flash, lu, lv, glintTime, enchanted);
            }
        }
    }

    private static final float[] capeMat = new float[12];
    private static final float[] cloakMat = new float[12];

    /** The cape's place behind the player and its swing, as RenderPlayer.renderEquippedItems works them out. */
    private static void capeMatrix(AbstractClientPlayer p, float bodyYaw, float t, float[] out) {
        double dx = p.field_71091_bM + (p.field_71094_bP - p.field_71091_bM) * t
            - (p.prevPosX + (p.posX - p.prevPosX) * t);
        double dy = p.field_71096_bN + (p.field_71095_bQ - p.field_71096_bN) * t
            - (p.prevPosY + (p.posY - p.prevPosY) * t);
        double dz = p.field_71097_bO + (p.field_71085_bR - p.field_71097_bO) * t
            - (p.prevPosZ + (p.posZ - p.prevPosZ) * t);
        double yaw = Math.toRadians(bodyYaw);
        double sin = Math.sin(yaw), cos = -Math.cos(yaw);
        float lift = Math.max(-6.0F, Math.min(32.0F, (float) dy * 10.0F));
        float back = Math.max(0.0F, (float) (dx * sin + dz * cos) * 100.0F);
        float side = (float) (dx * cos - dz * sin) * 100.0F;
        float step = p.prevCameraYaw + (p.cameraYaw - p.prevCameraYaw) * t;
        float walked = p.prevDistanceWalkedModified + (p.distanceWalkedModified - p.prevDistanceWalkedModified) * t;
        lift += (float) Math.sin(walked * 6.0F) * 32.0F * step;
        if (p.isSneaking()) lift += 25.0F;
        System.arraycopy(entity, 0, out, 0, 12);
        Affine.translate(out, 0.0F, 0.0F, 0.125F);
        Affine.rotateX(out, 6.0F + back / 2.0F + lift);
        Affine.rotateZ(out, side / 2.0F);
        Affine.rotateY(out, -side / 2.0F);
        Affine.rotateY(out, 180.0F);
    }

    /**
     * Where vanilla's held item code starts: the right arm's matrix as ModelRenderer.postRender leaves it (the part
     * matrix without its 1/16 model scale), copied into out. False when the arm is hidden or offset, which postRender
     * would treat differently.
     */
    public static boolean rightArmMatrix(ModelRenderer arm, float[] out) {
        if (arm.isHidden || !arm.showModel || arm.offsetX != 0 || arm.offsetY != 0 || arm.offsetZ != 0) return false;
        float[] m = partMats[3];
        float inv = 1F / S;
        for (int r = 0; r < 12; r += 4) {
            out[r] = m[r] * inv;
            out[r + 1] = m[r + 1] * inv;
            out[r + 2] = m[r + 2] * inv;
            out[r + 3] = m[r + 3];
        }
        return true;
    }

    /** The last player's entity matrix (3x4, row-major), for vanilla's held item and arrows. */
    public static float[] entityMatrix() {
        return entity;
    }

    // ------------------------------------------------------------------ matrices (3x4, row-major)

    /** out = a * b for affine 3x4 matrices. out may not alias a or b. */
    static void mul(float[] a, float[] b, float[] out) {
        for (int r = 0; r < 3; r++) {
            int ro = r * 4;
            float a0 = a[ro], a1 = a[ro + 1], a2 = a[ro + 2];
            out[ro] = a0 * b[0] + a1 * b[4] + a2 * b[8];
            out[ro + 1] = a0 * b[1] + a1 * b[5] + a2 * b[9];
            out[ro + 2] = a0 * b[2] + a1 * b[6] + a2 * b[10];
            out[ro + 3] = a0 * b[3] + a1 * b[7] + a2 * b[11] + a[ro + 3];
        }
    }

    /**
     * The entity's matrix as vanilla's doRender builds it for a player: translate to (x, y, z), turn by the body yaw,
     * flip to model space (scale -1, -1, 1), the player scale 0.9375 and the 1.5 block drop to the feet.
     */
    static void entityMatrix(double x, double y, double z, float bodyYaw, float[] out) {
        double rad = Math.toRadians(180.0F - bodyYaw);
        float c = (float) Math.cos(rad), s = (float) Math.sin(rad);
        float k = 0.9375F;
        float drop = -24.0F * S - 0.0078125F;
        // Ry(a) * diag(-k, -k, k), then translate (0, drop, 0) in that space: only y moves, by -k * drop.
        out[0] = -k * c;
        out[1] = 0;
        out[2] = k * s;
        out[3] = (float) x;
        out[4] = 0;
        out[5] = -k;
        out[6] = 0;
        out[7] = (float) y - k * drop;
        out[8] = k * s;
        out[9] = 0;
        out[10] = k * c;
        out[11] = (float) z;
    }

    /** A part's matrix in model space: offset, rotation point (scaled), then Z, Y, X rotations, then the 1/16 scale. */
    static void partMatrix(ModelRenderer p, float[] out) {
        // Most of a player's angles are zero at any moment: those need no sine or cosine.
        float ax = p.rotateAngleX, ay = p.rotateAngleY, az = p.rotateAngleZ;
        float cx = ax == 0 ? 1 : (float) Math.cos(ax), sx = ax == 0 ? 0 : (float) Math.sin(ax);
        float cy = ay == 0 ? 1 : (float) Math.cos(ay), sy = ay == 0 ? 0 : (float) Math.sin(ay);
        float cz = az == 0 ? 1 : (float) Math.cos(az), sz = az == 0 ? 0 : (float) Math.sin(az);
        // R = Rz * Ry * Rx
        float r00 = cz * cy, r01 = cz * sy * sx - sz * cx, r02 = cz * sy * cx + sz * sx;
        float r10 = sz * cy, r11 = sz * sy * sx + cz * cx, r12 = sz * sy * cx - cz * sx;
        float r20 = -sy, r21 = cy * sx, r22 = cy * cx;
        out[0] = r00 * S;
        out[1] = r01 * S;
        out[2] = r02 * S;
        out[3] = p.offsetX + p.rotationPointX * S;
        out[4] = r10 * S;
        out[5] = r11 * S;
        out[6] = r12 * S;
        out[7] = p.offsetY + p.rotationPointY * S;
        out[8] = r20 * S;
        out[9] = r21 * S;
        out[10] = r22 * S;
        out[11] = p.offsetZ + p.rotationPointZ * S;
    }

    // ------------------------------------------------------------------ GL

    /** Corners of each face as bits (1 = x max, 2 = y max, 4 = z max), in vanilla's vertex order (ModelBox). */
    private static final int V7 = 0, V0 = 1, V1 = 3, V2 = 2, V3 = 4, V4 = 5, V5 = 7, V6 = 6;
    private static final int[][] FACE_CORNERS = { { V4, V0, V1, V5 }, { V7, V3, V6, V2 }, { V4, V3, V7, V0 },
        { V1, V2, V6, V5 }, { V0, V7, V2, V1 }, { V3, V4, V5, V6 } };
    private static final float[][] FACE_NORMALS = { { 1, 0, 0 }, { -1, 0, 0 }, { 0, -1, 0 }, { 0, 1, 0 }, { 0, 0, -1 },
        { 0, 0, 1 } };
    /**
     * Texture rectangle of each face, as multiples of the box's width and depth (u) or height and depth (v) past its
     * texture origin: { u1w, u1d, u2w, u2d, v1h, v1d, v2h, v2d }.
     */
    private static final float[][] FACE_UV = { { 1, 1, 1, 2, 0, 1, 1, 1 }, { 0, 0, 0, 1, 0, 1, 1, 1 },
        { 0, 1, 1, 1, 0, 0, 0, 1 }, { 1, 1, 2, 1, 0, 1, 0, 0 }, { 0, 1, 1, 1, 0, 1, 1, 1 },
        { 1, 2, 2, 2, 0, 1, 1, 1 } };

    /**
     * { uW, uD, vH, vD } of vertex k of face f (TexturedQuad: 0 = (u2, v1), 1 = (u1, v1), 2 = (u1, v2), 3 = (u2, v2)).
     */
    private static float[] uvCoef(int f, int k) {
        float[] t = FACE_UV[f];
        boolean u2 = k == 0 || k == 3, v1 = k == 0 || k == 1;
        return new float[] { u2 ? t[2] : t[0], u2 ? t[3] : t[1], v1 ? t[4] : t[6], v1 ? t[5] : t[7] };
    }

    private static int program, vao, cubeVbo, instanceVbo;
    private static int uView, uProj, uMode, uGlintColor, uFogMode, uFogParams, uFogColor;
    private static FloatBuffer upload = BufferUtils.createFloatBuffer(F * 256);
    private static final FloatBuffer mat = BufferUtils.createFloatBuffer(16);
    private static final FloatBuffer proj = BufferUtils.createFloatBuffer(16);
    private static final FloatBuffer fogColor = BufferUtils.createFloatBuffer(16);
    private static final ByteBuffer flag = BufferUtils.createByteBuffer(16);
    private static final float[] glintRgb = new float[3];

    /** CLIENTM_PLAYER_CULL=0 draws both sides of every box, as vanilla does. */
    private static final boolean NO_CULL = "0".equals(System.getenv("CLIENTM_PLAYER_CULL"));

    private static final String VERT = "#version 330 core\n" + "layout(location = 0) in vec4 a_Corner;\n"
        + "layout(location = 1) in vec4 a_UvCoef;\n"
        + "layout(location = 2) in vec4 a_Normal;\n"
        + "layout(location = 3) in vec4 a_Row0;\n"
        + "layout(location = 4) in vec4 a_Row1;\n"
        + "layout(location = 5) in vec4 a_Row2;\n"
        + "layout(location = 6) in vec4 a_BoxMin;\n"
        + "layout(location = 7) in vec4 a_BoxSize;\n"
        + "layout(location = 8) in vec4 a_Uv;\n"
        + "layout(location = 9) in vec4 a_Dims;\n"
        + "layout(location = 10) in vec4 a_Color;\n"
        + "layout(location = 11) in vec4 a_Overlay;\n"
        + "layout(location = 12) in vec4 a_Light;\n"
        + "uniform mat4 u_View;\n"
        + "uniform mat4 u_Proj;\n"
        + "uniform float u_Mode;\n"
        + "out vec2 v_Uv;\n"
        + "out vec2 v_Glint0;\n"
        + "out vec2 v_Glint1;\n"
        + "out vec2 v_LightUv;\n"
        + "out vec4 v_Color;\n"
        + "out vec4 v_Overlay;\n"
        + "out float v_Lit;\n"
        + "out float v_FogCoord;\n"
        + "invariant gl_Position;\n"
        + "const vec3 L0 = vec3(0.16169041, 0.80845207, -0.56591645);\n"
        + "const vec3 L1 = vec3(-0.16169041, 0.80845207, 0.56591645);\n"
        + "vec2 glint(vec2 uv, float k) {\n"
        + "  float shift = a_Dims.w * (0.001 + k * 0.003) * 20.0;\n"
        + "  float a = radians(30.0 - k * 60.0);\n"
        + "  vec2 t = vec2(uv.x, uv.y + shift);\n"
        + "  return vec2(t.x * cos(a) - t.y * sin(a), t.x * sin(a) + t.y * cos(a)) / 3.0;\n"
        + "}\n"
        + "void main() {\n"
        + "  bool mirror = a_BoxMin.w > 0.5;\n"
        + "  vec3 c = a_Corner.xyz;\n"
        + "  if (mirror) c.x = 1.0 - c.x;\n"
        + "  vec4 p = vec4(a_BoxMin.xyz + c * a_BoxSize.xyz, 1.0);\n"
        + "  vec3 world = vec3(dot(a_Row0, p), dot(a_Row1, p), dot(a_Row2, p));\n"
        + "  vec4 eye = u_View * vec4(world, 1.0);\n"
        + "  vec3 n = a_Normal.xyz;\n"
        + "  if (mirror) n.x = -n.x;\n"
        + "  n = normalize(vec3(dot(a_Row0.xyz, n), dot(a_Row1.xyz, n), dot(a_Row2.xyz, n)));\n"
        // An opaque box's faces turned away from the camera are hidden by its own front: dropped before shading.
        + "  if (a_BoxSize.w > 0.5 && dot(mat3(u_View) * n, eye.xyz) > 0.0) {\n"
        + "    gl_Position = vec4(0.0, 0.0, 2.0, 1.0);\n"
        + "    return;\n"
        + "  }\n"
        + "  gl_Position = u_Proj * eye;\n"
        + "  v_FogCoord = abs(eye.z);\n"
        + "  float lit = min(1.0, 0.4 + 0.6 * max(dot(n, L0), 0.0) + 0.6 * max(dot(n, L1), 0.0));\n"
        + "  v_Lit = lit;\n"
        + "  v_Color = a_Color;\n"
        + "  v_Overlay = a_Overlay;\n"
        + "  vec2 px = vec2(a_Uv.x + a_UvCoef.x * a_Dims.x + a_UvCoef.y * a_Dims.z,\n"
        + "                 a_Uv.y + a_UvCoef.z * a_Dims.y + a_UvCoef.w * a_Dims.z);\n"
        + "  v_Uv = px * a_Uv.zw;\n"
        + "  v_Glint0 = glint(v_Uv, 0.0);\n"
        + "  v_Glint1 = glint(v_Uv, 1.0);\n"
        + "  v_LightUv = (a_Light.xy + 8.0) / 256.0;\n"
        + "}\n";

    private static final String FRAG = "#version 330 core\n" + "uniform sampler2D u_Tex;\n"
        + "uniform sampler2D u_Lightmap;\n"
        + "uniform float u_Mode;\n"
        + "uniform float u_NoMip;\n"
        + "uniform vec3 u_GlintColor;\n"
        + "uniform float u_FogMode;\n"
        + "uniform vec4 u_FogParams;\n"
        + "uniform vec4 u_FogColor;\n"
        + "in vec2 v_Uv;\n"
        + "in vec2 v_Glint0;\n"
        + "in vec2 v_Glint1;\n"
        + "in vec2 v_LightUv;\n"
        + "in vec4 v_Color;\n"
        + "in vec4 v_Overlay;\n"
        + "in float v_Lit;\n"
        + "in float v_FogCoord;\n"
        + "layout(location = 0) out vec4 fragColor;\n"
        + "float fogFactor() {\n"
        + "  if (u_FogMode < 0.5) return 1.0;\n"
        + "  float f;\n"
        + "  if (u_FogMode < 1.5) f = (u_FogParams.y - v_FogCoord) / (u_FogParams.y - u_FogParams.x);\n"
        + "  else if (u_FogMode < 2.5) f = exp(-u_FogParams.z * v_FogCoord);\n"
        + "  else { float e = u_FogParams.z * v_FogCoord; f = exp(-e * e); }\n"
        + "  return clamp(f, 0.0, 1.0);\n"
        + "}\n"
        + "void main() {\n"
        + "  vec3 lm = texture(u_Lightmap, v_LightUv).rgb;\n"
        + "  float fog = fogFactor();\n"
        + "  if (u_Mode > 0.5) {\n"
        + "    vec3 g0 = mix(u_FogColor.rgb, texture(u_Tex, v_Glint0).rgb * u_GlintColor * lm, fog);\n"
        + "    vec3 g1 = mix(u_FogColor.rgb, texture(u_Tex, v_Glint1).rgb * u_GlintColor * lm, fog);\n"
        + "    fragColor = vec4(g0 * g0 + g1 * g1, 1.0);\n"
        + "    return;\n"
        + "  }\n"
        + "  vec4 c = (u_NoMip > 0.5 ? textureLod(u_Tex, v_Uv, 0.0) : texture(u_Tex, v_Uv)) * v_Color;\n"
        + "  if (c.a <= 0.1) discard;\n"
        + "  c.rgb = mix(c.rgb, v_Overlay.rgb, v_Overlay.a);\n"
        + "  c.rgb = min(c.rgb * v_Lit, vec3(1.0)) * lm;\n"
        + "  c.rgb = mix(u_FogColor.rgb, c.rgb, fog);\n"
        + "  fragColor = c;\n"
        + "}\n";

    private static boolean init() {
        if (program != 0) return true;
        if (failedInit) return false;
        try {
            int p = link(VERT);
            uView = GL20.glGetUniformLocation(p, "u_View");
            uProj = GL20.glGetUniformLocation(p, "u_Proj");
            uMode = GL20.glGetUniformLocation(p, "u_Mode");
            uGlintColor = GL20.glGetUniformLocation(p, "u_GlintColor");
            uFogMode = GL20.glGetUniformLocation(p, "u_FogMode");
            uFogParams = GL20.glGetUniformLocation(p, "u_FogParams");
            uFogColor = GL20.glGetUniformLocation(p, "u_FogColor");

            // The unit cube: 6 faces x 2 triangles, each vertex { corner xyz, face } { uv coefficients } { normal }.
            FloatBuffer cube = BufferUtils.createFloatBuffer(36 * 12);
            int[] tri = { 0, 1, 2, 0, 2, 3 };
            for (int f = 0; f < 6; f++) for (int k : tri) {
                int c = FACE_CORNERS[f][k];
                cube.put((c & 1) != 0 ? 1 : 0)
                    .put((c & 2) != 0 ? 1 : 0)
                    .put((c & 4) != 0 ? 1 : 0)
                    .put(f);
                cube.put(uvCoef(f, k));
                cube.put(FACE_NORMALS[f])
                    .put(0);
            }
            cube.flip();

            int prevVao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
            int prevBuf = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
            int v = GL30.glGenVertexArrays();
            GL30.glBindVertexArray(v);
            int cb = GL15.glGenBuffers();
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, cb);
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER, cube, GL15.GL_STATIC_DRAW);
            for (int i = 0; i < 3; i++) {
                GL20.glEnableVertexAttribArray(i);
                GL20.glVertexAttribPointer(i, 4, GL11.GL_FLOAT, false, 48, i * 16L);
            }
            int ib = GL15.glGenBuffers();
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, ib);
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER, (long) STRIDE * 64, GL15.GL_STREAM_DRAW);
            for (int i = 0; i < INSTANCE_ATTRIBS; i++) {
                int loc = FIRST_INSTANCE_ATTRIB + i;
                GL20.glEnableVertexAttribArray(loc);
                GL20.glVertexAttribPointer(loc, 4, GL11.GL_FLOAT, false, STRIDE, i * 16L);
                GL33.glVertexAttribDivisor(loc, 1);
            }
            GL30.glBindVertexArray(prevVao);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, prevBuf);
            program = p;
            vao = v;
            cubeVbo = cb;
            instanceVbo = ib;
            ClientM.LOG.info("Native player rendering is ready");
            return true;
        } catch (Throwable t) {
            failedInit = true;
            ClientM.LOG.warn("Native player rendering is not available: {}", t.toString());
            return false;
        }
    }

    /**
     * A program from the given vertex shader and this renderer's fragment shader, samplers set (0 = texture, 1 =
     * lightmap).
     */
    static int link(String vert) {
        int vs = shader(GL20.GL_VERTEX_SHADER, vert);
        int fs = shader(GL20.GL_FRAGMENT_SHADER, FRAG);
        int p = GL20.glCreateProgram();
        GL20.glAttachShader(p, vs);
        GL20.glAttachShader(p, fs);
        GL20.glLinkProgram(p);
        if (GL20.glGetProgrami(p, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) {
            throw new IllegalStateException("link failed: " + GL20.glGetProgramInfoLog(p, 4096));
        }
        int prev = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        GL20.glUseProgram(p);
        GL20.glUniform1i(GL20.glGetUniformLocation(p, "u_Tex"), 0);
        GL20.glUniform1i(GL20.glGetUniformLocation(p, "u_Lightmap"), 1);
        GL20.glUseProgram(prev);
        return p;
    }

    private static int shader(int type, String source) {
        int s = GL20.glCreateShader(type);
        GL20.glShaderSource(s, source);
        GL20.glCompileShader(s);
        if (GL20.glGetShaderi(s, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
            throw new IllegalStateException("compile failed: " + GL20.glGetShaderInfoLog(s, 4096));
        }
        return s;
    }

    /** Draws everything gathered since begin(). Called once the world's entities are done. */
    public static void flush() {
        if (total == 0 && !NativeItems.any()) {
            clearFrame();
            return;
        }
        try {
            if (init()) draw();
        } catch (Throwable t) {
            fail(t);
        }
        clearFrame();
    }

    private static void draw() {
        // Lay all groups out in one buffer; each group's draw starts at its own base.
        if (upload.capacity() < total * F)
            upload = BufferUtils.createFloatBuffer(Math.max(total * F, upload.capacity() * 2));
        upload.clear();
        int base = 0;
        for (Group g : order) {
            g.base = base;
            upload.put(g.data, 0, g.count * F);
            base += g.count;
        }
        glint.base = base;
        upload.put(glint.data, 0, glint.count * F);
        upload.flip();

        int prevProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        int prevVao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        int prevBuf = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
        int prevUnit = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
        boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        int depthFunc = GL11.glGetInteger(GL11.GL_DEPTH_FUNC);
        GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK, flag);
        boolean depthMask = flag.get(0) != 0;
        int blendSrc = GL11.glGetInteger(GL11.GL_BLEND_SRC);
        int blendDst = GL11.glGetInteger(GL11.GL_BLEND_DST);

        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, instanceVbo);
        if (total > 0) GL15.glBufferData(GL15.GL_ARRAY_BUFFER, upload, GL15.GL_STREAM_DRAW);
        GL20.glUseProgram(program);
        GL30.glBindVertexArray(vao);

        mat.clear();
        GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, mat);
        GL20.glUniformMatrix4(uView, false, mat);
        proj.clear();
        GL11.glGetFloat(GL11.GL_PROJECTION_MATRIX, proj);
        GL20.glUniformMatrix4(uProj, false, proj);
        float fogMode = 0, fs = 0, fe = 0, fd = 0;
        fogColor.clear();
        if (GL11.glIsEnabled(GL11.GL_FOG)) {
            int mode = GL11.glGetInteger(GL11.GL_FOG_MODE);
            fogMode = mode == GL11.GL_EXP ? 2 : mode == GL11.GL_EXP2 ? 3 : 1;
            fs = GL11.glGetFloat(GL11.GL_FOG_START);
            fe = GL11.glGetFloat(GL11.GL_FOG_END);
            fd = GL11.glGetFloat(GL11.GL_FOG_DENSITY);
            GL11.glGetFloat(GL11.GL_FOG_COLOR, fogColor);
        }
        GL20.glUniform1f(uFogMode, fogMode);
        GL20.glUniform4f(uFogParams, fs, fe, fd, 0);
        GL20.glUniform4f(uFogColor, fogColor.get(0), fogColor.get(1), fogColor.get(2), 1);
        GlintModule.armourGlintColour(glintRgb);

        Minecraft mc = Minecraft.getMinecraft();
        GL13.glActiveTexture(GL13.GL_TEXTURE1);
        int prevLightmap = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        mc.getTextureManager()
            .bindTexture(((AccessorEntityRenderer_Lightmap) mc.entityRenderer).clientm$getLightmapLocation());
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        int prevTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glDepthFunc(GL11.GL_LEQUAL);
        GL11.glDepthMask(true);
        GL20.glUniform1f(uMode, 0);
        for (Group g : order) {
            if (g.count == 0) continue;
            mc.getTextureManager()
                .bindTexture(g.texture);
            point(g.base);
            GL31.glDrawArraysInstanced(GL11.GL_TRIANGLES, 0, 36, g.count);
        }
        if (glint.count > 0) {
            GL20.glUniform3f(uGlintColor, glintRgb[0], glintRgb[1], glintRgb[2]);
            GL20.glUniform1f(uMode, 1);
            mc.getTextureManager()
                .bindTexture(GLINT);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_ONE, GL11.GL_ONE);
            GL11.glDepthFunc(GL11.GL_EQUAL);
            GL11.glDepthMask(false);
            point(glint.base);
            GL31.glDrawArraysInstanced(GL11.GL_TRIANGLES, 0, 36, glint.count);
            GL11.glDisable(GL11.GL_BLEND);
            GL11.glDepthFunc(GL11.GL_LEQUAL);
            GL11.glDepthMask(true);
        }
        NativeItems.draw(mat, proj, fogMode, fs, fe, fd, fogColor.get(0), fogColor.get(1), fogColor.get(2), glintRgb);
        if (!loggedActive) {
            loggedActive = true;
            ClientM.LOG.info("Native player rendering is drawing ({} boxes on the first frame)", total);
        }

        GL11.glBlendFunc(blendSrc, blendDst);
        if (blend) GL11.glEnable(GL11.GL_BLEND);
        else GL11.glDisable(GL11.GL_BLEND);
        if (cull) GL11.glEnable(GL11.GL_CULL_FACE);
        GL11.glDepthFunc(depthFunc);
        GL11.glDepthMask(depthMask);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTexture);
        GL13.glActiveTexture(GL13.GL_TEXTURE1);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevLightmap);
        GL13.glActiveTexture(prevUnit);
        GL30.glBindVertexArray(prevVao);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, prevBuf);
        GL20.glUseProgram(prevProgram);
    }

    /** Points the instance attributes at the instance numbered base (GL 3.3 has no base instance for arrays). */
    private static void point(int base) {
        long start = (long) base * STRIDE;
        for (int i = 0; i < INSTANCE_ATTRIBS; i++) {
            GL20.glVertexAttribPointer(FIRST_INSTANCE_ATTRIB + i, 4, GL11.GL_FLOAT, false, STRIDE, start + i * 16L);
        }
    }
}
