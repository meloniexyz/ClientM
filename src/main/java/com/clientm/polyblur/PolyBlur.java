/*
 * PolyBlur, motion blur by Polyfrost: https://github.com/Polyfrost/PolyBlur
 * Copyright (C) Polyfrost and the PolyBlur contributors
 * This program is free software: you can redistribute it and/or modify it under the terms of the GNU General Public
 * License as published by the Free Software Foundation, version 3. It is distributed in the hope that it will be
 * useful, but WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR
 * PURPOSE. The full license is in assets/clientm/polyblur/LICENSE.txt.
 * Modified for ClientM, December 2026. The changes are listed at the class below.
 */
package com.clientm.polyblur;

import java.io.InputStream;
import java.util.Arrays;
import java.util.Scanner;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.util.MathHelper;

import org.lwjgl.opengl.GL20;

import com.clientm.render.ScreenPass;

/**
 * PolyBlur's blur for Minecraft 1.8.9, from its branch support/phosphor-fps-decay at commit b06b80b (2026-12-07), which
 * makes trails last as long at any frame rate. The shaders next to the license are its own files, unchanged,
 * except hand_only_glsl120.fsh, which is ClientM's.
 *
 * Changed for ClientM:
 * - Kotlin to Java, and its classes (FrameClock, PhosphorFeedback, MotionVelocity, MotionBlur, PhosphorBlur,
 * HybridHandPhosphor) joined into this one; the settings are in MotionBlurModule;
 * - drawn with ClientM's ScreenPass instead of Minecraft's post chains, so that it also runs on 1.7.10 and on Vulkan;
 * - the trail is kept in 16-bit float images;
 * - made to work above 1000 FPS: frame times are no longer cut off at 1 ms, and the camera's speed is measured over at
 * least 1/240 s (the mouse reports less often than such frames are drawn, so single frames jump between no turn and a
 * big one);
 * - the front view's pitch is turned round (as in PolyBlur's branch support/189-hybrid-yaw), and a smear under half a
 * pixel is left out (as in support/frame-cost);
 * - a blur for the held item alone (handOnly).
 */
public final class PolyBlur {

    private PolyBlur() {}

    public static final int PHOSPHOR = 0, UNITY = 1, HYBRID = 2;
    public static final int WEIGHTED_MAX = 0, LINEAR_MIX = 1, ALPHA_DECAY = 2;

    // ---------------------------------------------------------------- FrameClock

    private static final float REF_FPS = 240f;
    private static final int SMOOTH_FRAMES = 20;
    private static final float[] RECENT = new float[SMOOTH_FRAMES];
    private static int recentIndex;
    private static boolean seeded;
    private static long lastNs, frame;

    /** At the start of every frame. */
    public static void tick() {
        frame++;
        long now = System.nanoTime();
        if (lastNs != 0L) {
            float dt = Math.max(0.0001f, Math.min(0.1f, (now - lastNs) / 1e9f));
            if (!seeded) {
                Arrays.fill(RECENT, dt);
                seeded = true;
            }
            RECENT[recentIndex] = dt;
            recentIndex = (recentIndex + 1) % SMOOTH_FRAMES;
        }
        lastNs = now;
    }

    private static float smoothedDt() {
        float sum = 0;
        for (float dt : RECENT) sum += dt;
        return sum / SMOOTH_FRAMES;
    }

    private static float ditherPhase() {
        return (float) (frame * 0.618034 % 1.0);
    }

    // ---------------------------------------------------------------- PhosphorFeedback

    private static final float TUNED_FPS = 60f;

    private static float feedback(int mode, float strength) {
        float f = mode == WEIGHTED_MAX ? 0.69f + strength * 0.03f : strength / 10f;
        f = Math.max(0f, Math.min(0.99f, f));
        if (mode == ALPHA_DECAY) f = Math.min(0.675f, f * 0.95f);
        return f <= 0f ? 0f : (float) Math.pow(f, smoothedDt() * TUNED_FPS);
    }

    // ---------------------------------------------------------------- MotionVelocity

    /** max smear half length in UV units at full strength */
    private static final float MAX_BLUR = 0.08f;
    private static final float JITTER = 1f;
    private static final float DEFAULT_STRENGTH = 3f;
    private static final float MAX_STRENGTH = 10f;
    private static final float MAX_STRENGTH_GAIN = 4f;

    private static float velX, velY, samples, smearPixels;

    /** Where the camera pointed in the last frames (a ring), to measure its speed over at least 1/240 s. */
    private static final int PAST = 128;
    private static final long[] PAST_NS = new long[PAST];
    private static final float[] PAST_YAW = new float[PAST], PAST_PITCH = new float[PAST];
    private static int newest, count;

    private static void updateVelocity(int width, int height, float strength, float maxSamples) {
        Minecraft mc = Minecraft.getMinecraft();
        RenderManager camera = RenderManager.instance;
        float yaw = camera.playerViewY;
        float pitch = mc.gameSettings.thirdPersonView == 2 ? -camera.playerViewX : camera.playerViewX;

        // A gap (a pause, the blur was off) starts over
        if (count > 0 && lastNs - PAST_NS[newest] > 100_000_000L) count = 0;
        float dYaw = 0, dPitch = 0, dt = 1f / REF_FPS;
        for (int i = 0; i < count; i++) {
            int at = (newest - i + PAST) % PAST;
            dYaw = MathHelper.wrapAngleTo180_float(yaw - PAST_YAW[at]);
            dPitch = pitch - PAST_PITCH[at];
            dt = Math.max(0.0001f, (lastNs - PAST_NS[at]) / 1e9f);
            if (dt >= 1f / REF_FPS) break;
        }
        newest = (newest + 1) % PAST;
        PAST_NS[newest] = lastNs;
        PAST_YAW[newest] = yaw;
        PAST_PITCH[newest] = pitch;
        if (count < PAST) count++;

        float fovV = Math.max(1f, mc.gameSettings.fovSetting);
        float aspect = height > 0 ? (float) width / height : 1f;
        float fovH = fovV * aspect;

        float strengthGain = 1f
            + Math.max(0f, strength - DEFAULT_STRENGTH) / (MAX_STRENGTH - DEFAULT_STRENGTH) * (MAX_STRENGTH_GAIN - 1f);
        float ts = 1f / REF_FPS / dt * strengthGain;
        float vx = -(dYaw / fovH) * ts;
        float vy = dPitch / fovV * ts;

        float mag = (float) Math.hypot(vx, vy);
        float intensity = strength / 10f * MAX_BLUR;
        if (mag > 1e-6f) {
            float scale = Math.min(intensity, mag) / mag; // clamp magnitude to the max smear
            vx *= scale;
            vy *= scale;
        } else {
            vx = 0f;
            vy = 0f;
        }
        velX = vx;
        velY = vy;

        smearPixels = (float) Math.hypot(velX * width, velY * height);
        float wanted = Math.min(4f + Math.min(mag, intensity) / MAX_BLUR * (maxSamples - 4f), smearPixels);
        samples = Math.max(4f, Math.min(maxSamples, wanted));
    }

    // ---------------------------------------------------------------- MotionBlur (Unity)

    private static final ScreenPass.Image CURRENT = new ScreenPass.Image(false);
    private static int unity, velocityX, velocityY, samplesUniform, jitter;

    /** Smears the picture along the camera's movement. */
    public static void unity(Framebuffer target, float strength, float maxSamples) {
        updateVelocity(target.framebufferWidth, target.framebufferHeight, strength, maxSamples);
        if (smearPixels < 0.5f) return;
        if (unity == 0) {
            int p = ScreenPass.program(shader("unity_motion_blur_glsl120"), "DiffuseSampler");
            velocityX = GL20.glGetUniformLocation(p, "VelocityX");
            velocityY = GL20.glGetUniformLocation(p, "VelocityY");
            samplesUniform = GL20.glGetUniformLocation(p, "Samples");
            jitter = GL20.glGetUniformLocation(p, "Jitter");
            unity = p;
        }
        CURRENT.copy(target);
        ScreenPass.begin(unity);
        try {
            GL20.glUniform1f(velocityX, velX);
            GL20.glUniform1f(velocityY, velY);
            GL20.glUniform1f(samplesUniform, samples);
            GL20.glUniform1f(jitter, JITTER);
            ScreenPass.draw(unity, target, CURRENT.texture);
        } finally {
            ScreenPass.end(target);
        }
    }

    // ---------------------------------------------------------------- PhosphorBlur, HybridHandPhosphor

    private static final ScreenPass.Image WORLD = new ScreenPass.Image(false);
    private static ScreenPass.Image previous = new ScreenPass.Image(true), swap = new ScreenPass.Image(true);
    private static long lastFrame = -1L;
    private static Phosphor whole, hand;

    private static final class Phosphor {

        final int program, blendFactor, mode, ditherPhase;

        Phosphor(String name, String... samplers) {
            program = ScreenPass.program(shader(name), samplers);
            blendFactor = GL20.glGetUniformLocation(program, "BlendFactor");
            mode = GL20.glGetUniformLocation(program, "Mode");
            ditherPhase = GL20.glGetUniformLocation(program, "DitherPhase");
        }
    }

    /** Smears the last frames over this one. */
    public static void phosphor(Framebuffer target, int mode, float strength) {
        if (whole == null) whole = new Phosphor("phosphor_motion_blur_glsl120", "DiffuseSampler", "PrevSampler");
        phosphor(whole, target, mode, strength);
    }

    /** Hybrid: remembers the picture before the held item is drawn. */
    public static void snapshotWorld(Framebuffer target) {
        WORLD.copy(target);
    }

    /** Hybrid: the same trail, only where the held item is. */
    public static void hand(Framebuffer target, int mode, float strength) {
        if (WORLD.width != target.framebufferWidth || WORLD.height != target.framebufferHeight) return;
        if (hand == null) hand = new Phosphor("phosphor_hand_glsl120", "DiffuseSampler", "PrevSampler", "WorldSampler");
        phosphor(hand, target, mode, strength);
    }

    private static Phosphor handTrail;
    private static int compose;

    /**
     * Blurs the held item alone. Unlike in Hybrid, the item is kept in an image of its own, so its trail also shows
     * where the item was, and none of the world gets into it. Needs snapshotWorld first.
     */
    public static void handOnly(Framebuffer target, int mode, float strength) {
        if (WORLD.width != target.framebufferWidth || WORLD.height != target.framebufferHeight) return;
        if (handTrail == null) {
            Phosphor p = new Phosphor("hand_only_glsl120", "DiffuseSampler", "PrevSampler", "WorldSampler");
            compose = GL20.glGetUniformLocation(p.program, "Compose");
            handTrail = p;
        }
        CURRENT.copy(target);
        boolean continuous = nextTrail();
        ScreenPass.begin(handTrail.program);
        try {
            GL20.glUniform1f(handTrail.blendFactor, continuous ? feedback(mode, strength) : 0f);
            GL20.glUniform1f(handTrail.mode, mode);
            GL20.glUniform1f(compose, 0f);
            ScreenPass.draw(handTrail.program, swap, CURRENT.texture, previous.texture, WORLD.texture);
            GL20.glUniform1f(compose, 1f);
            ScreenPass.draw(handTrail.program, target, CURRENT.texture, swap.texture, WORLD.texture);
        } finally {
            ScreenPass.end(target);
        }
        swapTrail();
    }

    /** Fits the trail images to the picture. True when the last frame's trail can be carried on. */
    private static boolean nextTrail() {
        boolean resized = previous.size(CURRENT.width, CURRENT.height);
        swap.size(CURRENT.width, CURRENT.height);
        boolean continuous = !resized && frame == lastFrame + 1;
        lastFrame = frame;
        return continuous;
    }

    private static void swapTrail() {
        ScreenPass.Image t = previous;
        previous = swap;
        swap = t;
    }

    private static void phosphor(Phosphor p, Framebuffer target, int mode, float strength) {
        CURRENT.copy(target);
        boolean continuous = nextTrail();
        int world = p == hand ? WORLD.texture : CURRENT.texture;
        ScreenPass.begin(p.program);
        try {
            GL20.glUniform1f(p.blendFactor, continuous ? feedback(mode, strength) : 0f);
            GL20.glUniform1f(p.mode, mode);
            GL20.glUniform1f(p.ditherPhase, ditherPhase());
            ScreenPass.draw(p.program, swap, CURRENT.texture, previous.texture, world);
            ScreenPass.draw(p.program, target, CURRENT.texture, previous.texture, world);
        } finally {
            ScreenPass.end(target);
        }
        swapTrail();
    }

    /** Starts the trail over, when another kind of blur was picked. */
    public static void restart() {
        lastFrame = -1L;
    }

    public static void release() {
        CURRENT.release();
        WORLD.release();
        previous.release();
        swap.release();
        restart();
    }

    /**
     * One of PolyBlur's shaders. They are written for GLSL 1.20; the names that differ are swapped for ScreenPass's,
     * which fit the running game, and the default values go (they are always set, and Vulkan does not allow them).
     */
    private static String shader(String name) {
        InputStream in = PolyBlur.class.getResourceAsStream("/assets/clientm/polyblur/" + name + ".fsh");
        if (in == null) throw new IllegalStateException("shader " + name + " is missing");
        try (Scanner s = new Scanner(in, "UTF-8").useDelimiter("\\A")) {
            return s.next()
                .replace("#version 120", "")
                .replace("varying vec2 texCoord;", "")
                .replaceAll("(uniform float \\w+) = [0-9.]+;", "$1;")
                .replace("texture2D(", "TEX(")
                .replace("gl_FragColor", "o_Color")
                .replaceAll("\\btexCoord\\b", "UV");
        }
    }
}
