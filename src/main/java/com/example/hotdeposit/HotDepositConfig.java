package com.example.hotdeposit;

import net.neoforged.neoforge.common.ModConfigSpec;

public class HotDepositConfig {
    public final ModConfigSpec.IntValue scanRadius;
    public final ModConfigSpec.BooleanValue includeHotbar;
    public final ModConfigSpec.BooleanValue playSound;
    public final ModConfigSpec.BooleanValue showActionBarMessage;
    public final ModConfigSpec.BooleanValue spawnParticles;

    public HotDepositConfig(ModConfigSpec.Builder builder) {
        builder.push("GeneralSettings");

        scanRadius = builder.comment("The radius (in blocks) around the player to search for containers.")
                .defineInRange("scanRadius", 8, 1, 32);

        includeHotbar = builder.comment("Whether to deposit items from the player's hotbar (slots 0-8).")
                .define("includeHotbar", false);

        playSound = builder.comment("Whether to play a satisfying sound effect when items are deposited.")
                .define("playSound", true);

        showActionBarMessage = builder.comment("Whether to display success or feedback messages above the hotbar.")
                .define("showActionBarMessage", true);

        spawnParticles = builder.comment("Whether to spawn a trail of green villager particles flying from the player to the chests.")
                .define("spawnParticles", true);

        builder.pop();
    }
}
