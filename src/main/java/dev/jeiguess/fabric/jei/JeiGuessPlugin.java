package dev.jeiguess.fabric.jei;

import dev.jeiguess.fabric.ModContext;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.resources.ResourceLocation;

/** Registered through fabric.mod.json's jei_mod_plugin entrypoint. */
@JeiPlugin
public final class JeiGuessPlugin implements IModPlugin {
    private static final ResourceLocation PLUGIN_UID = new ResourceLocation("jeiguess", "jei_plugin");

    public JeiGuessPlugin() {
    }

    @Override
    public ResourceLocation getPluginUid() {
        return PLUGIN_UID;
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime jeiRuntime) {
        ModContext.INSTANCE.onRuntimeAvailable(jeiRuntime);
    }

    @Override
    public void onRuntimeUnavailable() {
        ModContext.INSTANCE.onRuntimeUnavailable();
    }
}
