package com.thirdwick.autofish.config;

import com.thirdwick.autofish.AutoFishMod;
import cc.polyfrost.oneconfig.config.Config;
import cc.polyfrost.oneconfig.config.annotations.Slider;
import cc.polyfrost.oneconfig.config.annotations.Switch;
import cc.polyfrost.oneconfig.config.data.Mod;
import cc.polyfrost.oneconfig.config.data.ModType;

public class AutoFishConfig extends Config {
    @Switch(name = "Enable auto fishing")
    public static transient boolean autoFishEnabled = false;

    @Switch(name = "Randomize delays")
    public static boolean randomizeDelays = true;

    @Slider(name = "Reaction delay minimum (ms)", min = 50f, max = 2000f, step = 50)
    public static float reactionDelayMin = 100f;

    @Slider(name = "Reaction delay maximum (ms)", min = 50f, max = 2000f, step = 50)
    public static float reactionDelayMax = 300f;

    @Slider(name = "Recast delay minimum (ms)", min = 100f, max = 5000f, step = 50)
    public static float recastDelayMin = 500f;

    @Slider(name = "Recast delay maximum (ms)", min = 100f, max = 5000f, step = 50)
    public static float recastDelayMax = 1400f;

    public AutoFishConfig() {
        super(new Mod(AutoFishMod.NAME, ModType.UTIL_QOL), AutoFishMod.MOD_ID + ".json");
        initialize();
    }
}
