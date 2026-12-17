package dev.jeiguess.fabric.mixin;

import dev.jeiguess.fabric.ModContext;
import mezz.jei.gui.input.GuiTextFieldFilter;
import mezz.jei.gui.overlay.IngredientListOverlay;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Captures JEI's live search widget. Drawing is deliberately done later, from
 * ScreenEvents.afterRender: JEI's foreground pass runs before inventory widgets,
 * so drawing there would hide most of the panel underneath the inventory.
 * Input is handled through Fabric's cancellable screen events, not through JEI internals.
 */
@Mixin(value = IngredientListOverlay.class, priority = 1500)
public abstract class IngredientListOverlayMixin {
    @Shadow
    @Final
    private GuiTextFieldFilter searchField;

    @Inject(method = "drawForeground", at = @At("TAIL"))
    private void jeiguess$observeSearchField(Minecraft minecraft, GuiGraphics graphics, int mouseX, int mouseY,
                                              float partialTick, CallbackInfo callbackInfo) {
        ModContext.INSTANCE.overlay().observe(searchField);
    }
}
