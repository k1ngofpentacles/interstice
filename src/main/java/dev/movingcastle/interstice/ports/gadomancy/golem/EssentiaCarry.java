// SPDX-License-Identifier: MIT
package dev.movingcastle.interstice.ports.gadomancy.golem;

import com.leclowndu93150.thaumaturge.api.golems.IGolemAPI;
import com.leclowndu93150.thaumaturge.api.golems.GolemTrait;
import com.leclowndu93150.thaumaturge.registry.TTGolemParts;
import com.leclowndu93150.thaumaturge.registry.TTGolemTraits;
import net.minecraft.resources.ResourceLocation;

/**
 * How much essentia a golem carries per trip (decision Q3 a, 2026-11-27). The original's carry by golem type (wood 4, clay 8, stone 16,
 * iron 32) times 3.9, the same scale as the jar (64 in the original, 250 here); the hauler addon (two hands) adds the original's earth
 * upgrade step, also times 3.9. The host has no carry stat and no earth upgrade. Brass takes the original's stone, void the original's
 * thaumium; Gadomancy's silverwood the original's clay (carry 8, {@code g2-decisions.md}); any other material (another mod's) carries 31.
 * This one class holds the table.
 */
public final class EssentiaCarry {
    /** A material this table does not know (another mod's) carries what a clay golem does. */
    public static final int UNKNOWN = 31;
    public static final int UNKNOWN_HAULER_STEP = 31;

    private EssentiaCarry() {
    }

    /** The base carry of a material id ({@code thaumaturge:wood} ...), or {@link #UNKNOWN}. */
    public static int base(ResourceLocation material) {
        if (material == null) {
            return UNKNOWN;
        }
        String ns = material.getNamespace();
        String path = material.getPath();
        if (ns.equals("thaumaturge")) {
            return switch (path) {
                case "wood" -> 16;
                case "clay" -> 31;
                case "brass" -> 62;
                case "iron", "thaumium", "void" -> 125;
                default -> UNKNOWN;
            };
        }
        if (ns.equals("gadomancy") && path.equals("silverwood")) {
            return 31;
        }
        return UNKNOWN;
    }

    /** The hauler addon's extra carry for a material id (the original's earth-upgrade step times 3.9). */
    public static int haulerStep(ResourceLocation material) {
        if (material == null) {
            return UNKNOWN_HAULER_STEP;
        }
        String ns = material.getNamespace();
        String path = material.getPath();
        if (ns.equals("thaumaturge")) {
            return switch (path) {
                case "wood" -> 16;
                case "clay" -> 31;
                case "brass", "iron", "thaumium", "void" -> 62;
                default -> UNKNOWN_HAULER_STEP;
            };
        }
        if (ns.equals("gadomancy") && path.equals("silverwood")) {
            return 31;
        }
        return UNKNOWN_HAULER_STEP;
    }

    /** The table for a material id and a hauler flag (unit-tested without a golem). */
    public static int limit(ResourceLocation material, boolean hauler) {
        return base(material) + (hauler ? haulerStep(material) : 0);
    }

    /** What this golem carries: by its material, plus the step when it has the hauler addon or the hauler trait. */
    public static int limit(IGolemAPI golem) {
        ResourceLocation material = TTGolemParts.materials().getKey(golem.properties().material());
        boolean hauler = golem.properties().addon() == TTGolemParts.ADDON_HAULER.get()
                || golem.properties().hasTrait((GolemTrait) TTGolemTraits.HAULER.get());
        return limit(material, hauler);
    }
}
