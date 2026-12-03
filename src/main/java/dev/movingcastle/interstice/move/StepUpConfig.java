package dev.movingcastle.interstice.move;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Server config for the player step-up (A0). One file, shared by every player on the server; no client toggle. */
public final class StepUpConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.BooleanValue ENABLED;
    public static final ModConfigSpec.DoubleValue HEIGHT;
    public static final ModConfigSpec.BooleanValue SLOW;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.comment("Players step up one block without jumping (Interstice). Mobs are untouched.").push("stepUp");
        ENABLED = b.comment("Turn the player step-up on or off. Off removes the modifier from every online player.")
                .define("enabled", true);
        HEIGHT = b.comment("Step height for players, in blocks. Vanilla is 0.6; 1.0 is one full block.")
                .defineInRange("height", 1.0, 0.6, 1.0);
        SLOW = b.comment("Each one-block step slows the player briefly, more when tired; stairs and slabs do not.")
                .define("slow", true);
        b.pop();
        SPEC = b.build();
    }

    private StepUpConfig() {
    }
}
