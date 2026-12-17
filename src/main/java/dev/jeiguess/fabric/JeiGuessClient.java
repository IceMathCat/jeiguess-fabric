package dev.jeiguess.fabric;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.ResourceLocation;

public final class JeiGuessClient implements ClientModInitializer {
    /** Our input layer runs before JEI's default-phase handlers, which also listen to these events. */
    private static final ResourceLocation EARLY_INPUT = new ResourceLocation("jeiguess", "early_input");

    @Override
    public void onInitializeClient() {
        ModContext context = ModContext.INSTANCE;
        context.initialize(FabricLoader.getInstance().getConfigDir());

        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            var keyPress = ScreenKeyboardEvents.allowKeyPress(screen);
            keyPress.addPhaseOrdering(EARLY_INPUT, Event.DEFAULT_PHASE);
            keyPress.register(EARLY_INPUT,
                (currentScreen, keyCode, scanCode, modifiers) -> !context.overlay().handleKeyPressed(keyCode, modifiers));
            var mouseClick = ScreenMouseEvents.allowMouseClick(screen);
            mouseClick.addPhaseOrdering(EARLY_INPUT, Event.DEFAULT_PHASE);
            mouseClick.register(EARLY_INPUT,
                (currentScreen, mouseX, mouseY, button) -> !context.overlay().handleMouseClicked(mouseX, mouseY, button));
            var mouseRelease = ScreenMouseEvents.allowMouseRelease(screen);
            mouseRelease.addPhaseOrdering(EARLY_INPUT, Event.DEFAULT_PHASE);
            mouseRelease.register(EARLY_INPUT,
                (currentScreen, mouseX, mouseY, button) -> !context.overlay().handleMouseReleased(button));
            var mouseScroll = ScreenMouseEvents.allowMouseScroll(screen);
            mouseScroll.addPhaseOrdering(EARLY_INPUT, Event.DEFAULT_PHASE);
            mouseScroll.register(EARLY_INPUT,
                (currentScreen, mouseX, mouseY, horizontalAmount, verticalAmount) ->
                    !context.overlay().handleMouseScrolled(mouseX, mouseY, verticalAmount));

            // afterRender is the outermost screen paint pass. Drawing from JEI's
            // own foreground hook is too early: inventory widgets are painted over it.
            ScreenEvents.afterRender(screen).register((currentScreen, graphics, mouseX, mouseY, tickDelta) -> {
                try {
                    context.overlay().render(client, graphics, mouseX, mouseY);
                } catch (Throwable throwable) {
                    context.reportOverlayFailure(throwable);
                }
            });
        });
    }
}
