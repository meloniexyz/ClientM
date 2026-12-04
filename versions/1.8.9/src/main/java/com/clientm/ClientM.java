package com.clientm;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.clientm.module.ModuleManager;

import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.relauncher.Side;

@Mod(
    modid = ClientM.MODID,
    name = "ClientM",
    version = "0.1.0-1.8.9",
    acceptedMinecraftVersions = "[1.8.9]",
    clientSideOnly = true)
public class ClientM {

    public static final String MODID = "clientm";
    public static final Logger LOG = LogManager.getLogger(MODID);

    public static ModuleManager modules;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        if (event.getSide() != Side.CLIENT) return;
        modules = new ModuleManager(new java.io.File(event.getModConfigurationDirectory(), "clientm.json"));
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        if (event.getSide() != Side.CLIENT) return;
        modules.init();
        if (com.clientm.debug.SmokeTest.requested())
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(new com.clientm.debug.SmokeTest());
        LOG.info("ClientM (1.8.9) loaded with {} modules", modules.all().size());
    }
}
