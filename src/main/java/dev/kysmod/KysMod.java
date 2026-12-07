package dev.kysmod;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;

@Mod(KysMod.MOD_ID)
public final class KysMod {
    public static final String MOD_ID = "kys_server_mod";

    public KysMod(IEventBus modBus) {
        NeoForge.EVENT_BUS.addListener(KysCommands::register);
    }
}
