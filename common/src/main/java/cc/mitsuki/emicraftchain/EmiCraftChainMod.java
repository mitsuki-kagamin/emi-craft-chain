package cc.mitsuki.emicraftchain;

import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

/**
 * Loader-agnostic constants and bootstrap. The actual entry points live in
 * the loader projects (EmiCraftChainNeoForge, EmiCraftChainFabric) and call
 * {@link #init()}.
 */
public final class EmiCraftChainMod {
    public static final String MODID = "emi_craft_chain";
    public static final Logger LOGGER = LogUtils.getLogger();

    private EmiCraftChainMod() {}

    public static void init() {
        LOGGER.info("EMI Craft Chain loading");
    }
}
