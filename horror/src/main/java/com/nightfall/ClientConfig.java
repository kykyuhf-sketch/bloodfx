package com.nightfall;

import net.minecraftforge.common.ForgeConfigSpec;

/** Remembers whether jump scares are switched on. */
final class ClientConfig {
    static final ForgeConfigSpec SPEC;
    static final ForgeConfigSpec.BooleanValue SCREAMERS;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        SCREAMERS = builder.define("screamers", true);
        SPEC = builder.build();
    }
}
