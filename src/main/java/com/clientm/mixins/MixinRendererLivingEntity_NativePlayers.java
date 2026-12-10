package com.clientm.mixins;

import java.nio.FloatBuffer;

import net.minecraft.block.Block;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.entity.RenderPlayer;
import net.minecraft.client.renderer.entity.RendererLivingEntity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.init.Items;
import net.minecraft.item.EnumAction;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.IItemRenderer;
import net.minecraftforge.client.MinecraftForgeClient;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.common.MinecraftForge;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.clientm.render.players.Affine;
import com.clientm.render.players.EventGate;
import com.clientm.render.players.NativeItems;
import com.clientm.render.players.NativePlayers;

/**
 * Takes plain players over from vanilla's doRender while the native batch is open: the pose is worked out with
 * vanilla's own code, body and armour go to {@link NativePlayers}, and the held item, stuck arrows and nametag are
 * drawn the vanilla way under the same matrix.
 */
@Mixin(RendererLivingEntity.class)
public abstract class MixinRendererLivingEntity_NativePlayers {

    @Shadow
    protected ModelBase mainModel;

    @Shadow
    protected abstract float renderSwingProgress(EntityLivingBase entity, float partialTicks);

    @Shadow
    protected abstract float handleRotationFloat(EntityLivingBase entity, float partialTicks);

    @Shadow
    protected abstract void passSpecialRender(EntityLivingBase entity, double x, double y, double z);

    @Shadow
    protected abstract void renderArrowsStuckInEntity(EntityLivingBase entity, float partialTicks);

    private static final FloatBuffer clientm$matrix = BufferUtils.createFloatBuffer(16);

    @Inject(method = "doRender(Lnet/minecraft/entity/EntityLivingBase;DDDFF)V", at = @At("HEAD"), cancellable = true)
    private void clientm$nativePlayer(EntityLivingBase entity, double x, double y, double z, float yaw,
        float partialTicks, CallbackInfo ci) {
        if (!NativePlayers.accepting() || ((Object) this).getClass() != RenderPlayer.class
            || !(entity instanceof AbstractClientPlayer)) return;
        if (!EventGate.refresh()) return;
        RenderPlayer renderer = (RenderPlayer) (Object) this;
        AbstractClientPlayer p = (AbstractClientPlayer) entity;
        if (!NativePlayers.eligible(renderer, p)) return;
        RendererLivingEntity self = (RendererLivingEntity) (Object) this;
        try {
            if (EventGate.livingPre
                && MinecraftForge.EVENT_BUS.post(new RenderLivingEvent.Pre(entity, self, x, y, z))) {
                ci.cancel();
                return;
            }
            ModelBiped main = renderer.modelBipedMain;
            main.onGround = renderSwingProgress(p, partialTicks);
            main.isRiding = false;
            main.isChild = false;
            float bodyYaw = clientm$lerpAngle(p.prevRenderYawOffset, p.renderYawOffset, partialTicks);
            float headYaw = clientm$lerpAngle(p.prevRotationYawHead, p.rotationYawHead, partialTicks);
            float pitch = p.prevRotationPitch + (p.rotationPitch - p.prevRotationPitch) * partialTicks;
            float age = handleRotationFloat(p, partialTicks);
            float limbAmount = p.prevLimbSwingAmount + (p.limbSwingAmount - p.prevLimbSwingAmount) * partialTicks;
            float limbSwing = p.limbSwing - p.limbSwingAmount * (1.0F - partialTicks);
            if (limbAmount > 1.0F) limbAmount = 1.0F;
            main.setLivingAnimations(p, limbSwing, limbAmount, partialTicks);
            main.setRotationAngles(limbSwing, limbAmount, age, headYaw - bodyYaw, pitch, 0.0625F, p);

            NativePlayers.addPlayer(renderer, p, x, y, z, bodyYaw, partialTicks);
            clientm$equipped(renderer, p, partialTicks);
            passSpecialRender(p, x, y, z);
            if (EventGate.livingPost) MinecraftForge.EVENT_BUS.post(new RenderLivingEvent.Post(entity, self, x, y, z));
        } catch (Throwable t) {
            NativePlayers.fail(t);
            return; // vanilla draws this one
        }
        ci.cancel();
    }

    private static float clientm$lerpAngle(float from, float to, float partialTicks) {
        float d = to - from;
        while (d < -180.0F) d += 360.0F;
        while (d >= 180.0F) d -= 360.0F;
        return from + partialTicks * d;
    }

    /** Arrows and the held item, as RenderPlayer.renderEquippedItems draws them, under the player's matrix. */
    private void clientm$equipped(RenderPlayer renderer, AbstractClientPlayer p, float partialTicks) {
        // Nothing else to draw by hand, and a held item NativeItems draws: placed with plain arithmetic, no GL.
        if (!EventGate.specialsPre && !EventGate.specialsPost && p.getArrowCountInEntity() == 0) {
            ItemStack held = p.inventory.getCurrentItem();
            if (held == null) return;
            if (p.fishEntity == null && NativeItems.handles(p, held)
                && NativePlayers.rightArmMatrix(renderer.modelBipedMain.bipedRightArm, clientm$hand)) {
                clientm$heldItemNative(p, held, partialTicks);
                return;
            }
        }
        float[] m = NativePlayers.entityMatrix();
        clientm$matrix.clear();
        clientm$matrix.put(m[0])
            .put(m[4])
            .put(m[8])
            .put(0)
            .put(m[1])
            .put(m[5])
            .put(m[9])
            .put(0)
            .put(m[2])
            .put(m[6])
            .put(m[10])
            .put(0)
            .put(m[3])
            .put(m[7])
            .put(m[11])
            .put(1)
            .flip();
        GL11.glPushMatrix();
        try {
            GL11.glMultMatrix(clientm$matrix);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glEnable(GL12.GL_RESCALE_NORMAL);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            GL11.glColor3f(1.0F, 1.0F, 1.0F);
            boolean renderItem = true;
            if (EventGate.specialsPre) {
                RenderPlayerEvent.Specials.Pre event = new RenderPlayerEvent.Specials.Pre(p, renderer, partialTicks);
                if (MinecraftForge.EVENT_BUS.post(event)) return;
                renderItem = event.renderItem;
            }
            if (p.getArrowCountInEntity() > 0) renderArrowsStuckInEntity(p, partialTicks);
            ItemStack held = p.inventory.getCurrentItem();
            if (held != null && renderItem) clientm$heldItem(renderer, p, held, partialTicks);
            if (EventGate.specialsPost) {
                MinecraftForge.EVENT_BUS.post(new RenderPlayerEvent.Specials.Post(p, renderer, partialTicks));
            }
        } finally {
            GL11.glDisable(GL12.GL_RESCALE_NORMAL);
            GL11.glEnable(GL11.GL_CULL_FACE);
            GL11.glPopMatrix();
        }
    }

    private static final float[] clientm$hand = new float[12];

    /**
     * The held item part of RenderPlayer.renderEquippedItems for an item NativeItems draws, with its GL transforms
     * done on {@link #clientm$hand} (the right arm's matrix). Blocks and custom renderers never get here.
     */
    private void clientm$heldItemNative(AbstractClientPlayer p, ItemStack stack, float partialTicks) {
        float[] m = clientm$hand;
        Affine.translate(m, -0.0625F, 0.4375F, 0.0625F);
        EnumAction action = p.getItemInUseCount() > 0 ? stack.getItemUseAction() : null;
        if (stack.getItem() == Items.bow) {
            float f = 0.625F;
            Affine.translate(m, 0.0F, 0.125F, 0.3125F);
            Affine.rotateY(m, -20.0F);
            Affine.scale(m, f, -f, f);
            Affine.rotateX(m, -100.0F);
            Affine.rotateY(m, 45.0F);
        } else if (stack.getItem()
            .isFull3D()) {
                float f = 0.625F;
                if (stack.getItem()
                    .shouldRotateAroundWhenRendering()) {
                    Affine.rotateZ(m, 180.0F);
                    Affine.translate(m, 0.0F, -0.125F, 0.0F);
                }
                if (action == EnumAction.block) {
                    Affine.translate(m, 0.05F, 0.0F, -0.1F);
                    Affine.rotateY(m, -50.0F);
                    Affine.rotateX(m, -10.0F);
                    Affine.rotateZ(m, -60.0F);
                }
                Affine.translate(m, 0.0F, 0.1875F, 0.0F);
                Affine.scale(m, f, -f, f);
                Affine.rotateX(m, -100.0F);
                Affine.rotateY(m, 45.0F);
            } else {
                float f = 0.375F;
                Affine.translate(m, 0.25F, 0.1875F, -0.1875F);
                Affine.scale(m, f, f, f);
                Affine.rotateZ(m, 60.0F);
                Affine.rotateX(m, -90.0F);
                Affine.rotateZ(m, 20.0F);
            }
        int colour = stack.getItem()
            .getColorFromItemStack(stack, 0);
        int light = p.isBurning() ? 15728880 : p.getBrightnessForRender(partialTicks);
        NativeItems.add(p, stack, colour, light % 65536, light / 65536, m);
    }

    /**
     * RenderPlayer.renderEquippedItems' held item part, unchanged (the path for anything NativeItems does not draw).
     */
    private void clientm$heldItem(RenderPlayer renderer, AbstractClientPlayer p, ItemStack itemstack1,
        float partialTicks) {
        GL11.glPushMatrix();
        renderer.modelBipedMain.bipedRightArm.postRender(0.0625F);
        GL11.glTranslatef(-0.0625F, 0.4375F, 0.0625F);

        if (p.fishEntity != null) {
            itemstack1 = new ItemStack(Items.stick);
        }

        EnumAction enumaction = null;

        if (p.getItemInUseCount() > 0) {
            enumaction = itemstack1.getItemUseAction();
        }

        IItemRenderer customRenderer = MinecraftForgeClient
            .getItemRenderer(itemstack1, IItemRenderer.ItemRenderType.EQUIPPED);
        boolean is3D = (customRenderer != null && customRenderer.shouldUseRenderHelper(
            IItemRenderer.ItemRenderType.EQUIPPED,
            itemstack1,
            IItemRenderer.ItemRendererHelper.BLOCK_3D));
        float f2;

        if (is3D || itemstack1.getItem() instanceof ItemBlock && RenderBlocks.renderItemIn3d(
            Block.getBlockFromItem(itemstack1.getItem())
                .getRenderType())) {
            f2 = 0.5F;
            GL11.glTranslatef(0.0F, 0.1875F, -0.3125F);
            f2 *= 0.75F;
            GL11.glRotatef(20.0F, 1.0F, 0.0F, 0.0F);
            GL11.glRotatef(45.0F, 0.0F, 1.0F, 0.0F);
            GL11.glScalef(-f2, -f2, f2);
        } else if (itemstack1.getItem() == Items.bow) {
            f2 = 0.625F;
            GL11.glTranslatef(0.0F, 0.125F, 0.3125F);
            GL11.glRotatef(-20.0F, 0.0F, 1.0F, 0.0F);
            GL11.glScalef(f2, -f2, f2);
            GL11.glRotatef(-100.0F, 1.0F, 0.0F, 0.0F);
            GL11.glRotatef(45.0F, 0.0F, 1.0F, 0.0F);
        } else if (itemstack1.getItem()
            .isFull3D()) {
                f2 = 0.625F;

                if (itemstack1.getItem()
                    .shouldRotateAroundWhenRendering()) {
                    GL11.glRotatef(180.0F, 0.0F, 0.0F, 1.0F);
                    GL11.glTranslatef(0.0F, -0.125F, 0.0F);
                }

                if (p.getItemInUseCount() > 0 && enumaction == EnumAction.block) {
                    GL11.glTranslatef(0.05F, 0.0F, -0.1F);
                    GL11.glRotatef(-50.0F, 0.0F, 1.0F, 0.0F);
                    GL11.glRotatef(-10.0F, 1.0F, 0.0F, 0.0F);
                    GL11.glRotatef(-60.0F, 0.0F, 0.0F, 1.0F);
                }

                GL11.glTranslatef(0.0F, 0.1875F, 0.0F);
                GL11.glScalef(f2, -f2, f2);
                GL11.glRotatef(-100.0F, 1.0F, 0.0F, 0.0F);
                GL11.glRotatef(45.0F, 0.0F, 1.0F, 0.0F);
            } else {
                f2 = 0.375F;
                GL11.glTranslatef(0.25F, 0.1875F, -0.1875F);
                GL11.glScalef(f2, f2, f2);
                GL11.glRotatef(60.0F, 0.0F, 0.0F, 1.0F);
                GL11.glRotatef(-90.0F, 1.0F, 0.0F, 0.0F);
                GL11.glRotatef(20.0F, 0.0F, 0.0F, 1.0F);
            }

        RenderManager rm = RenderManager.instance;
        if (itemstack1.getItem()
            .requiresMultipleRenderPasses()) {
            for (int k = 0; k < itemstack1.getItem()
                .getRenderPasses(itemstack1.getItemDamage()); ++k) {
                int i = itemstack1.getItem()
                    .getColorFromItemStack(itemstack1, k);
                GL11.glColor4f((i >> 16 & 255) / 255.0F, (i >> 8 & 255) / 255.0F, (i & 255) / 255.0F, 1.0F);
                rm.itemRenderer.renderItem(p, itemstack1, k);
            }
        } else {
            int k = itemstack1.getItem()
                .getColorFromItemStack(itemstack1, 0);
            GL11.glColor4f((k >> 16 & 255) / 255.0F, (k >> 8 & 255) / 255.0F, (k & 255) / 255.0F, 1.0F);
            rm.itemRenderer.renderItem(p, itemstack1, 0);
        }

        GL11.glPopMatrix();
    }
}
