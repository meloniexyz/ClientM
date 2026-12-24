package com.clientm.render;

import java.nio.FloatBuffer;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms.TransformType;
import net.minecraft.client.renderer.block.model.ItemTransformVec3f;
import net.minecraft.client.resources.model.IBakedModel;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.EnumAction;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.client.model.IPerspectiveAwareModel;

import org.lwjgl.BufferUtils;
import org.lwjgl.util.vector.Matrix4f;
import org.lwjgl.util.vector.Vector3f;

import com.clientm.module.impl.OldAnimationsModule;

/**
 * Puts held flat items (swords, tools, food, rods) where 1.7.10 draws them. In 1.8 each item model brings its own
 * position; here that position is undone and 1.7's fixed one takes its place. Blocks are left alone, because 1.8 kept
 * their position, and so are 3D item models from resource packs, which 1.7's position would not fit.
 */
public final class OldItemTransforms {

    private static final Vector3f X = new Vector3f(1, 0, 0), Y = new Vector3f(0, 1, 0), Z = new Vector3f(0, 0, 1);
    private static final float SIXTEENTH = 0.0625f;

    /** What is known about a model: the inverse of its own position per view, or null to leave the model alone. */
    private static final class Undo {

        FloatBuffer firstPerson, thirdPerson;
    }

    private static final Map<IBakedModel, Undo> MODELS = new WeakHashMap<>();

    /** Set while the first-person hand is drawn. */
    private static boolean inHand;
    /** The mob or player whose held item is being drawn, or null. */
    private static EntityLivingBase holder;
    private static boolean pushed;

    private OldItemTransforms() {}

    public static void hand(boolean drawing) {
        inHand = drawing && OldAnimationsModule.firstPerson();
    }

    public static void holder(EntityLivingBase entity) {
        holder = OldAnimationsModule.thirdPerson() ? entity : null;
    }

    /** Right before a model applies its own position. */
    public static void begin(ItemStack stack, IBakedModel model, TransformType type) {
        pushed = false;
        boolean first = inHand && type == TransformType.FIRST_PERSON;
        if (!first && (holder == null || type != TransformType.THIRD_PERSON)) return;
        if (stack == null || model == null) return;
        Undo undo = MODELS.get(model);
        if (undo == null) MODELS.put(model, undo = inspect(model));
        FloatBuffer own = first ? undo.firstPerson : undo.thirdPerson;
        if (own == null) return;

        pushed = true;
        GlStateManager.pushMatrix();
        if (first) firstPerson(stack.getItem());
        else thirdPerson(stack.getItem());
        sprite();
        own.rewind();
        GlStateManager.multMatrix(own);
        // The game doubles every flat item just before applying the model's position (RenderItem.preTransform)
        GlStateManager.scale(0.5f, 0.5f, 0.5f);
    }

    public static void end() {
        if (!pushed) return;
        pushed = false;
        GlStateManager.popMatrix();
    }

    /** ItemRenderer.renderItemInFirstPerson, its last step. */
    private static void firstPerson(Item item) {
        if (item.shouldRotateAroundWhenRendering()) GlStateManager.rotate(180, 0, 1, 0);
    }

    /** RenderPlayer.renderEquippedItems (RenderBiped has the same numbers), after the arm's own position. */
    private static void thirdPerson(Item item) {
        if (item == Items.bow) {
            GlStateManager.translate(0, 0.125f, 0.3125f);
            GlStateManager.rotate(-20, 0, 1, 0);
            GlStateManager.scale(0.625f, -0.625f, 0.625f);
            GlStateManager.rotate(-100, 1, 0, 0);
            GlStateManager.rotate(45, 0, 1, 0);
        } else if (item.isFull3D()) {
            if (item.shouldRotateAroundWhenRendering()) {
                GlStateManager.rotate(180, 0, 0, 1);
                GlStateManager.translate(0, -0.125f, 0);
            }
            if (blocking(holder)) {
                GlStateManager.translate(0.05f, 0, -0.1f);
                GlStateManager.rotate(-50, 0, 1, 0);
                GlStateManager.rotate(-10, 1, 0, 0);
                GlStateManager.rotate(-60, 0, 0, 1);
            }
            GlStateManager.translate(0, 0.1875f, 0);
            GlStateManager.scale(0.625f, -0.625f, 0.625f);
            GlStateManager.rotate(-100, 1, 0, 0);
            GlStateManager.rotate(45, 0, 1, 0);
        } else {
            GlStateManager.translate(0.25f, 0.1875f, -0.1875f);
            GlStateManager.scale(0.375f, 0.375f, 0.375f);
            GlStateManager.rotate(60, 0, 0, 1);
            GlStateManager.rotate(-90, 1, 0, 0);
            GlStateManager.rotate(20, 0, 0, 1);
        }
    }

    private static boolean blocking(EntityLivingBase entity) {
        if (!(entity instanceof EntityPlayer)) return false;
        EntityPlayer p = (EntityPlayer) entity;
        return p.getItemInUseCount() > 0 && p.getItemInUse() != null
            && p.getItemInUse().getItemUseAction() == EnumAction.BLOCK;
    }

    /**
     * ItemRenderer.renderItem's position for a flat picture, then the step from 1.8's item model to 1.7's: 1.7 draws
     * the picture from x = 1 to 0 and z = 0 to -1/16; the model has it from 0 to 1, around z = 1/2, and is drawn at half
     * size around its middle.
     */
    private static void sprite() {
        GlStateManager.translate(0, -0.3f, 0);
        GlStateManager.scale(1.5f, 1.5f, 1.5f);
        GlStateManager.rotate(50, 0, 1, 0);
        GlStateManager.rotate(335, 0, 0, 1);
        GlStateManager.translate(-0.9375f, -0.0625f, 0);

        GlStateManager.translate(1, 0, 7.5f * SIXTEENTH);
        GlStateManager.rotate(180, 0, 1, 0);
        GlStateManager.translate(0.5f, 0.5f, 0.5f);
        GlStateManager.scale(2, 2, 2);
    }

    private static Undo inspect(IBakedModel model) {
        Undo undo = new Undo();
        if (model.isBuiltInRenderer() || model.isGui3d() || !flat(model)) return undo;
        undo.firstPerson = inverse(model, TransformType.FIRST_PERSON);
        undo.thirdPerson = inverse(model, TransformType.THIRD_PERSON);
        return undo;
    }

    /** Whether everything in the model lies in the thin slice 1.8 makes out of an item's picture. */
    private static boolean flat(IBakedModel model) {
        boolean any = false;
        for (int side = -1; side < 6; side++) {
            List<BakedQuad> quads = side < 0 ? model.getGeneralQuads() : model.getFaceQuads(EnumFacing.getFront(side));
            for (BakedQuad quad : quads) {
                int[] data = quad.getVertexData();
                int stride = data.length / 4;
                if (stride < 3) return false;
                for (int v = 0; v < 4; v++) {
                    float z = Float.intBitsToFloat(data[v * stride + 2]);
                    if (Math.abs(z - 0.5f) > 0.6f * SIXTEENTH) return false;
                }
                any = true;
            }
        }
        return any;
    }

    /** The inverse of the position the game (or Forge) is about to apply, or null if there is none. */
    private static FloatBuffer inverse(IBakedModel model, TransformType type) {
        Matrix4f m = new Matrix4f();
        if (model instanceof IPerspectiveAwareModel) {
            javax.vecmath.Matrix4f f = ((IPerspectiveAwareModel) model).handlePerspective(type).getRight();
            if (f != null) {
                // vecmath counts rows first, LWJGL columns first
                m.m00 = f.m00; m.m10 = f.m01; m.m20 = f.m02; m.m30 = f.m03;
                m.m01 = f.m10; m.m11 = f.m11; m.m21 = f.m12; m.m31 = f.m13;
                m.m02 = f.m20; m.m12 = f.m21; m.m22 = f.m22; m.m32 = f.m23;
                m.m03 = f.m30; m.m13 = f.m31; m.m23 = f.m32; m.m33 = f.m33;
            }
        } else {
            ItemTransformVec3f t = model.getItemCameraTransforms().getTransform(type);
            m.translate(t.translation);
            m.rotate((float) Math.toRadians(t.rotation.y), Y);
            m.rotate((float) Math.toRadians(t.rotation.x), X);
            m.rotate((float) Math.toRadians(t.rotation.z), Z);
            m.scale(t.scale);
        }
        if (m.invert() == null) return null;
        FloatBuffer out = BufferUtils.createFloatBuffer(16);
        m.store(out);
        return out;
    }
}
