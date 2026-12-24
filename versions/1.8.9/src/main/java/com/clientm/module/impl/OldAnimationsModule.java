package com.clientm.module.impl;

import net.minecraft.block.material.Material;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.potion.Potion;
import net.minecraft.util.MovingObjectPosition;

import com.clientm.module.Category;
import com.clientm.module.Module;
import com.clientm.setting.BoolSetting;

/**
 * 1.7 Animations: the held item, the arm and the camera move the way they do in 1.7.10. Only pictures change: nothing
 * here sends a packet, breaks a block or alters a hit. The numbers are those of 1.7.10's own renderer; the item
 * positions are in {@link com.clientm.render.OldItemTransforms}.
 */
public class OldAnimationsModule extends Module {

    /** How far 1.7 and 1.8 lower the eyes while sneaking. */
    private static final float SNEAK_DROP = 0.08f;

    private static OldAnimationsModule instance;

    private final BoolSetting blockHit = add(new BoolSetting("blockHit", "Swing while blocking / using", true));
    private final BoolSetting firstPerson = add(new BoolSetting("firstPerson", "Item position in hand", true));
    private final BoolSetting thirdPerson = add(new BoolSetting("thirdPerson", "Item position on players", true));
    private final BoolSetting blockPose = add(new BoolSetting("blockPose", "Sword block pose on players", true));
    private final BoolSetting punch = add(new BoolSetting("punch", "Punch blocks while using", true));
    private final BoolSetting missSwing = add(new BoolSetting("missSwing", "Swing on every click after a miss", true));
    private final BoolSetting itemSwitch = add(new BoolSetting("itemSwitch", "Item switch animation", true));
    private final BoolSetting sneak = add(new BoolSetting("sneak", "Smooth sneaking camera", true));
    private final BoolSetting hurtTilt = add(new BoolSetting("hurtTilt", "Hurt camera tilt", true));
    private final BoolSetting redArmour = add(new BoolSetting("redArmour", "Armour flashes on hit", true));

    private float drop, prevDrop;

    public OldAnimationsModule() {
        super("oldanimations", "1.7 Animations", Category.VISUAL, true);
        instance = this;
    }

    @Override
    public String description() {
        return "Block hitting, item positions and sneaking as in 1.7";
    }

    @Override
    public void onEnable() {
        drop = prevDrop = 0;
    }

    /**
     * 1.7 moves the player itself: down in one tick, and back up by keeping 0.4 of the distance every tick. The camera
     * is drawn between two ticks, which makes both smooth.
     */
    @Override
    public void onTick() {
        prevDrop = drop;
        drop = mc.thePlayer != null && mc.thePlayer.isSneaking() ? SNEAK_DROP : drop * 0.4f;
    }

    /** The camera's eye height, given the game's own (which jumps by the whole sneaking distance at once). */
    public static float eyeHeight(Entity viewer, float vanilla, float partialTicks) {
        OldAnimationsModule m = instance;
        if (m == null || !m.enabled || !m.sneak.value || viewer != mc.thePlayer || mc.thePlayer.isPlayerSleeping()) {
            return vanilla;
        }
        float standing = viewer.isSneaking() ? vanilla + SNEAK_DROP : vanilla;
        return standing - (m.prevDrop + (m.drop - m.prevDrop) * partialTicks);
    }

    /**
     * The moment within the tick that the hurt tilt is drawn for. The tilt's formula is the same in both versions, but
     * 1.7 handles a hit in the tick that also counts the hurt timer down for the first time, so its first frame is
     * already at 9 of 10 and the camera snaps over. 1.8 handles it between two ticks and shows 10 to 9 first, which
     * eases in. A timer that was not counted down yet is drawn as 9 here, until the next tick goes on from there.
     */
    public static float hurtTiltTicks(Entity viewer, float partialTicks) {
        OldAnimationsModule m = instance;
        if (m == null || !m.enabled || !m.hurtTilt.value || !(viewer instanceof EntityLivingBase)) return partialTicks;
        EntityLivingBase e = (EntityLivingBase) viewer;
        return e.hurtTime > 0 && e.hurtTime == e.maxHurtTime ? 1 : partialTicks;
    }

    public static boolean blockHit() {
        return instance != null && instance.enabled && instance.blockHit.value;
    }

    public static boolean firstPerson() {
        return instance != null && instance.enabled && instance.firstPerson.value;
    }

    public static boolean thirdPerson() {
        return instance != null && instance.enabled && instance.thirdPerson.value;
    }

    public static boolean blockPose() {
        return instance != null && instance.enabled && instance.blockPose.value;
    }

    public static boolean itemSwitch() {
        return instance != null && instance.enabled && instance.itemSwitch.value;
    }

    public static boolean redArmour() {
        return instance != null && instance.enabled && instance.redArmour.value;
    }

    /**
     * A click while 1.8 still holds back clicks after a miss (10 ticks). 1.7 has no such wait and swings each time.
     * The counter is also set to 10000 while a screen is open; that is no miss.
     */
    public static void onClick(int leftClickCounter) {
        OldAnimationsModule m = instance;
        if (m == null || !m.enabled || !m.missSwing.value || leftClickCounter <= 0 || leftClickCounter > 10) return;
        if (mc.thePlayer != null) swing(mc.thePlayer);
    }

    /** Every tick with the attack button held: 1.7 keeps punching the block even while an item is in use. */
    public static void onAttackHeld(int leftClickCounter) {
        OldAnimationsModule m = instance;
        if (m == null || !m.enabled || !m.punch.value || leftClickCounter > 0) return;
        EntityPlayerSP player = mc.thePlayer;
        MovingObjectPosition hit = mc.objectMouseOver;
        if (player == null || !player.isUsingItem() || !player.isAllowEdit()) return;
        if (hit == null || hit.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK) return;
        if (mc.theWorld.getBlockState(hit.getBlockPos()).getBlock().getMaterial() == Material.air) return;
        mc.effectRenderer.addBlockHitEffects(hit.getBlockPos(), hit.sideHit);
        swing(player);
    }

    /** EntityLivingBase.swingItem without telling the server. */
    private static void swing(EntityPlayerSP p) {
        int length = 6;
        if (p.isPotionActive(Potion.digSpeed)) {
            length = 6 - (1 + p.getActivePotionEffect(Potion.digSpeed).getAmplifier());
        } else if (p.isPotionActive(Potion.digSlowdown)) {
            length = 6 + (1 + p.getActivePotionEffect(Potion.digSlowdown).getAmplifier()) * 2;
        }
        if (!p.isSwingInProgress || p.swingProgressInt >= length / 2 || p.swingProgressInt < 0) {
            p.swingProgressInt = -1;
            p.isSwingInProgress = true;
        }
    }
}
