package com.buildbuddy.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Build Buddy — a client-side helper for following building tutorials.
 * It only measures and shows guides; it never places or breaks blocks.
 */
public final class BuildBuddyClient implements ClientModInitializer {
    public static final String MOD_ID = "buildbuddy";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(id("buildbuddy"));

    private static KeyMapping markKey;
    private static KeyMapping toggleKey;
    private static KeyMapping nextKey;
    private static KeyMapping prevKey;

    /** Marked corners (null = not set). */
    static BlockPos corner1;
    static BlockPos corner2;
    /** Which corner the next press sets. */
    private static boolean nextIsFirst = true;
    static boolean enabled = true;

    static String toastText = "";
    static long toastUntil = 0L;

    private static int tick = 0;

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }

    @Override
    public void onInitializeClient() {
        TutorialSteps.load();

        markKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.buildbuddy.mark", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, CATEGORY));
        toggleKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.buildbuddy.toggle", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_O, CATEGORY));
        nextKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.buildbuddy.next_step", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_BRACKET, CATEGORY));
        prevKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.buildbuddy.prev_step", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_LEFT_BRACKET, CATEGORY));

        ClientTickEvents.END_CLIENT_TICK.register(BuildBuddyClient::onTick);
        HudElementRegistry.addLast(id("build_hud"), BuildHud::extract);
    }

    private static void onTick(Minecraft mc) {
        LocalPlayer player = mc.player;
        ClientLevel level = mc.level;

        while (toggleKey.consumeClick()) {
            enabled = !enabled;
            toast("Build Buddy " + (enabled ? "ON" : "OFF"));
        }
        while (markKey.consumeClick()) {
            if (player == null) continue;
            if (player.isShiftKeyDown()) {
                corner1 = null;
                corner2 = null;
                nextIsFirst = true;
                toast("Corners cleared");
                continue;
            }
            BlockPos target = lookedAtBlock(mc);
            if (target == null) {
                toast("Look at a block to mark it");
                continue;
            }
            if (nextIsFirst) {
                corner1 = target;
                corner2 = null;
                toast("Corner 1 set: " + fmt(target));
            } else {
                corner2 = target;
                toast("Corner 2 set: " + fmt(target));
            }
            nextIsFirst = !nextIsFirst;
            if (level != null) {
                level.playLocalSound(player.getX(), player.getY(), player.getZ(),
                        SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.3F, nextIsFirst ? 1.4F : 1.0F, false);
            }
        }
        while (nextKey.consumeClick()) {
            TutorialSteps.load();
            TutorialSteps.next();
            toast("Step " + TutorialSteps.position());
        }
        while (prevKey.consumeClick()) {
            TutorialSteps.load();
            TutorialSteps.previous();
            toast("Step " + TutorialSteps.position());
        }

        tick++;
        if (enabled && level != null && player != null && tick % 10 == 0) {
            drawGuides(level);
        }
    }

    /** The block under the crosshair, or null. */
    static BlockPos lookedAtBlock(Minecraft mc) {
        HitResult hit = mc.hitResult;
        if (hit instanceof BlockHitResult blockHit && hit.getType() == HitResult.Type.BLOCK) {
            return blockHit.getBlockPos();
        }
        return null;
    }

    /** Particle guides: corner markers, box outline and the center line. */
    private static void drawGuides(ClientLevel level) {
        if (corner1 != null) marker(level, corner1);
        if (corner2 != null) marker(level, corner2);
        if (corner1 == null || corner2 == null) return;

        int minX = Math.min(corner1.getX(), corner2.getX());
        int minY = Math.min(corner1.getY(), corner2.getY());
        int minZ = Math.min(corner1.getZ(), corner2.getZ());
        int maxX = Math.max(corner1.getX(), corner2.getX()) + 1;
        int maxY = Math.max(corner1.getY(), corner2.getY()) + 1;
        int maxZ = Math.max(corner1.getZ(), corner2.getZ()) + 1;

        // Keep huge boxes from spamming particles.
        int step = Math.max(1, (maxX - minX + maxY - minY + maxZ - minZ) / 96);

        // 12 edges of the box.
        for (int x = minX; x <= maxX; x += step) {
            dot(level, x, minY, minZ); dot(level, x, minY, maxZ);
            dot(level, x, maxY, minZ); dot(level, x, maxY, maxZ);
        }
        for (int y = minY; y <= maxY; y += step) {
            dot(level, minX, y, minZ); dot(level, minX, y, maxZ);
            dot(level, maxX, y, minZ); dot(level, maxX, y, maxZ);
        }
        for (int z = minZ; z <= maxZ; z += step) {
            dot(level, minX, minY, z); dot(level, maxX, minY, z);
            dot(level, minX, maxY, z); dot(level, maxX, maxY, z);
        }

        // Center lines on the floor (great for symmetric builds).
        double cx = (minX + maxX) / 2.0;
        double cz = (minZ + maxZ) / 2.0;
        for (int x = minX; x <= maxX; x += step) {
            level.addParticle(ParticleTypes.HAPPY_VILLAGER, x, minY + 0.05, cz, 0, 0, 0);
        }
        for (int z = minZ; z <= maxZ; z += step) {
            level.addParticle(ParticleTypes.HAPPY_VILLAGER, cx, minY + 0.05, z, 0, 0, 0);
        }
    }

    private static void dot(ClientLevel level, double x, double y, double z) {
        level.addParticle(ParticleTypes.END_ROD, x, y, z, 0, 0, 0);
    }

    private static void marker(ClientLevel level, BlockPos pos) {
        for (int i = 0; i < 4; i++) {
            level.addParticle(ParticleTypes.FLAME,
                    pos.getX() + 0.5, pos.getY() + 1.1 + i * 0.25, pos.getZ() + 0.5, 0, 0, 0);
        }
    }

    static String fmt(BlockPos p) {
        return p.getX() + ", " + p.getY() + ", " + p.getZ();
    }

    static void toast(String text) {
        toastText = text;
        toastUntil = System.currentTimeMillis() + 2000L;
    }
}
