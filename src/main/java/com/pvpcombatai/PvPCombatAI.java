package com.pvpcombatai;

import com.pvpcombatai.client.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.InputEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;
import org.lwjgl.input.Keyboard;

import java.io.File;

@Mod(modid = "pvpcombatai", name = "PvP Combat AI", version = "1.0.0",
        clientSideOnly = true, acceptableRemoteVersions = "*", acceptedMinecraftVersions = "[1.8.9]")
public class PvPCombatAI {
    private Config config;
    private Engine engine;
    private Hud hud;
    private final KeyBinding panel = key("Abrir painel da IA", Keyboard.KEY_P);
    private final KeyBinding toggle = key("Ativar/desativar IA", Keyboard.KEY_O);
    private final KeyBinding hudKey = key("Mostrar/ocultar HUD", Keyboard.KEY_I);
    private final KeyBinding editor = key("Editor do HUD", Keyboard.KEY_K);
    private final KeyBinding target = key("Alternar alvo prioritário", Keyboard.KEY_L);

    private static KeyBinding key(String name, int code) {
        return new KeyBinding(name, code, "PvP Combat AI");
    }

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        File dir = new File(event.getModConfigurationDirectory(), "pvpcombatai");
        dir.mkdirs();
        config = new Config(new File(dir, "config.properties"));
        engine = new Engine(config, new File(dir, "padroes.dat"));
        hud = new Hud(config, engine);
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        for (KeyBinding k : new KeyBinding[]{panel, toggle, hudKey, editor, target})
            ClientRegistry.registerKeyBinding(k);
        MinecraftForge.EVENT_BUS.register(this);
        MinecraftForge.EVENT_BUS.register(hud);
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END) engine.tick();
    }

    @SubscribeEvent
    public void onKey(InputEvent.KeyInputEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (panel.isPressed()) mc.displayGuiScreen(new GuiPanel(config, engine, hud));
        if (editor.isPressed()) mc.displayGuiScreen(new GuiHudEditor(config, engine, hud));
        if (toggle.isPressed()) {
            config.enabled = !config.enabled;
            engine.clearRuntime();
            config.save();
        }
        if (hudKey.isPressed()) {
            config.hudVisible = !config.hudVisible;
            config.save();
        }
        if (target.isPressed()) engine.cycleTarget();
    }

    @SubscribeEvent
    public void onAttack(AttackEntityEvent event) {
        if (event.entityPlayer == Minecraft.getMinecraft().thePlayer) engine.markCombat();
    }

    @SubscribeEvent
    public void onDisconnect(FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
        engine.save();
    }
}
