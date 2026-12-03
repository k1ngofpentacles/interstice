// SPDX-License-Identifier: MIT
package dev.movingcastle.interstice.ports.gadomancy.client;

import com.leclowndu93150.thaumaturge.api.aspect.AspectInstance;
import com.leclowndu93150.thaumaturge.api.aspect.AspectList;
import com.leclowndu93150.thaumaturge.api.aspect.Aspects;
import com.leclowndu93150.thaumaturge.api.aspect.IAspect;
import com.leclowndu93150.thaumaturge.api.essentia.EssentiaList;
import com.leclowndu93150.thaumaturge.content.essentia.jar.AbstractBlockEntityJar;
import com.leclowndu93150.thaumaturge.content.golem.EntityThaumaturgeGolem;
import com.leclowndu93150.thaumaturge.registry.TTDataComponents;
import com.leclowndu93150.thaumaturge.registry.TTItems;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.movingcastle.interstice.ports.gadomancy.golem.CarriedEssentia;
import dev.movingcastle.interstice.ports.gadomancy.golem.EssentiaCarry;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * Shows the essentia a golem carries (original: the golem visibly held a filled jar, its level {@code 64 x carried / carry limit}):
 * the host's jar item with {@code essentia_contents} set to the golem's aspect, filled to {@code 250 x carried / limit}, in front of
 * the golem's body where the host draws an item held in its main hand, only while that hand is empty.
 *
 * <p><b>Normally the host draws it</b> (look pass, chief, 2026-11-27): {@code mixin.gadomancy.client.GolemRendererMixin} gives the host's
 * render state the jar from {@link #jarOf}, so the host model raises its arms and holds it, and {@link #hostDraws} switches the
 * pass below off. The pass is the fallback for a host version the optional mixin no longer fits.
 *
 * <p>The host golem's renderer is a plain {@code EntityRenderer} (no living-render event, no layers, and its held-item draw is
 * private), so this draws from the level render stage after entities, for golems within {@link #RANGE} of the camera that have the
 * synced attachment. Nothing runs while no golem carries anything beyond one pass over the loaded entities per frame. Shape, pose
 * and scale are a plain first pass for the look review.
 */
public final class GolemCarryRenderer {
    private static final double RANGE = 48.0;
    /** The jar's capacity in the host (a jar item shows its fluid against 250). */
    private static final int JAR = AbstractBlockEntityJar.CAPACITY;
    /**
     * Where the jar sits: the place and size at which the host draws an item in the golem's main hand ({@code GolemRenderer}: body
     * anchor, 0.125 up and 0.5 forward in a model scaled 0.6, item scale 0.5). The body pivot is 5 model pixels above the feet, so
     * in blocks: {@code 0.6 x (5/16 + 0.125)} up, {@code 0.6 x 0.5} forward, scale {@code 0.6 x 0.5}; forward is pulled in to 0.22 because the arms hang while the hand is empty, so the jar rests against the
     * chest, below the face, between the arms (look pass, chief, 2026-11-27).
     */
    private static final double FORWARD = 0.22;
    private static final double HEIGHT = 0.2625;
    private static final float SCALE = 0.3F;
    private static final Map<Long, ItemStack> JARS = new HashMap<>();
    /** Set by {@code mixin.gadomancy.client.GolemRendererMixin} once the host renderer takes the jar: this class then draws nothing. */
    public static volatile boolean hostDraws;

    private GolemCarryRenderer() {
    }

    /** Registered on the game bus by {@link GadomancyClient} (client dist, Gadomancy loaded), not by annotation. */
    public static void onRender(RenderLevelStageEvent event) {
        if (hostDraws || event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }
        Vec3 cam = event.getCamera().getPosition();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        boolean drew = false;
        for (Entity entity : level.entitiesForRendering()) {
            if (!(entity instanceof EntityThaumaturgeGolem golem) || !golem.getMainHandItem().isEmpty() || !golem.isAlive()
                    || golem.distanceToSqr(cam) > RANGE * RANGE) {
                continue;
            }
            CarriedEssentia carried = CarriedEssentia.get(golem);
            if (carried == null) {
                continue;
            }
            ItemStack jar = jarFor(level, carried, EssentiaCarry.limit(golem));
            if (jar.isEmpty()) {
                continue;
            }
            Vec3 at = golem.getPosition(partial);
            float yaw = Mth.rotLerp(partial, golem.yBodyRotO, golem.yBodyRot);
            double rad = Math.toRadians(yaw);
            pose.pushPose();
            pose.translate(at.x - cam.x - Math.sin(rad) * FORWARD, at.y - cam.y + HEIGHT, at.z - cam.z + Math.cos(rad) * FORWARD);
            pose.mulPose(Axis.YP.rotationDegrees(180.0F - yaw));
            pose.scale(SCALE, SCALE, SCALE);
            int light = LevelRenderer.getLightColor(level, BlockPos.containing(golem.getX(), golem.getY() + 0.5, golem.getZ()));
            mc.getItemRenderer().renderStatic(jar, ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY, pose, buffers, level, golem.getId());
            pose.popPose();
            drew = true;
        }
        if (drew) {
            buffers.endBatch();
        }
    }

    /** The jar a golem shows for what it carries, or empty: for the host renderer (the mixin) and the fallback pass. */
    public static ItemStack jarOf(EntityThaumaturgeGolem golem) {
        CarriedEssentia carried = CarriedEssentia.get(golem);
        if (carried == null || !(golem.level() instanceof ClientLevel level)) {
            return ItemStack.EMPTY;
        }
        return jarFor(level, carried, EssentiaCarry.limit(golem));
    }

    /** The jar item for a carry: filled to carried / limit of the jar's 250, cached by aspect and fill. */
    private static ItemStack jarFor(ClientLevel level, CarriedEssentia carried, int limit) {
        int fill = Math.max(1, Math.min(JAR, Math.round((float) JAR * carried.amount() / Math.max(1, limit))));
        long key = ((long) carried.aspect().location().hashCode() << 32) | fill;
        ItemStack cached = JARS.get(key);
        if (cached != null) {
            return cached;
        }
        ResourceKey<IAspect> aspectKey = carried.aspect();
        Holder<IAspect> aspect = Aspects.resolve(level, aspectKey);
        if (aspect == null) {
            return ItemStack.EMPTY;
        }
        ItemStack jar = new ItemStack(TTItems.JAR_NORMAL.get());
        jar.set(TTDataComponents.ESSENTIA_CONTENTS.get(), new EssentiaList(AspectList.of(new AspectInstance(aspect, fill))));
        if (JARS.size() > 256) {
            JARS.clear();
        }
        JARS.put(key, jar);
        return jar;
    }
}
