package com.thirdwick.autofish;

import com.thirdwick.autofish.config.AutoFishConfig;
import com.thirdwick.autofish.fishing.AutoFishingController;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;

@Mod(modid = AutoFishMod.MOD_ID, name = AutoFishMod.NAME, version = AutoFishMod.VERSION, clientSideOnly = true)
public class AutoFishMod {
    public static final String MOD_ID = "autofish";
    public static final String NAME = "Auto Fish";
    public static final String VERSION = "1.0.0";

    @Mod.EventHandler
    public void onInitialize(FMLInitializationEvent event) {
        new AutoFishConfig();
        MinecraftForge.EVENT_BUS.register(new AutoFishingController());
    }
}
