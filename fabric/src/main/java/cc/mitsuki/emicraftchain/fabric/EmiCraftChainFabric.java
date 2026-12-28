package cc.mitsuki.emicraftchain.fabric;

import cc.mitsuki.emicraftchain.EmiCraftChainMod;
import cc.mitsuki.emicraftchain.client.KeyBindings;
import cc.mitsuki.emicraftchain.executor.CraftExecutor;
import cc.mitsuki.emicraftchain.hud.FarmListHud;
import cc.mitsuki.emicraftchain.jei.ChainKeyHandler;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.minecraft.client.KeyMapping;

/**
 * Fabric entry point: wires the loader-agnostic code in :common to Fabric
 * API callbacks. JEI finds the plugin through the "jei_mod_plugin"
 * entrypoint in fabric.mod.json.
 */
public class EmiCraftChainFabric implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        EmiCraftChainMod.init();

        // hoveredSlot is made public by emi_craft_chain.accesswidener.
        ChainKeyHandler.setHoveredSlotLookup(screen -> screen.hoveredSlot);

        KeyMapping.Category.register(KeyBindings.CATEGORY.id());
        KeyMappingHelper.registerKeyMapping(KeyBindings.OPEN_CHAIN);
        ClientTickEvents.END_CLIENT_TICK.register(client -> CraftExecutor.clientTick());
        HudElementRegistry.attachElementAfter(VanillaHudElements.EXPERIENCE_LEVEL, FarmListHud.LAYER_ID, FarmListHud::render);

        // Fabric has no global "key pressed in a screen" event: hook every
        // screen as it opens. Returning false from allowKeyPress cancels it.
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) ->
                ScreenKeyboardEvents.allowKeyPress(screen).register((s, event) ->
                        !ChainKeyHandler.onKeyPressed(s, event)));
    }
}
