package polymorphia.flint;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;

/** Connects Flint to the game when it loads. */
public final class Main implements ModInitializer {
    @Override
    public void onInitialize() {
        Net.register();
        Events.register();
        CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> Commands.register(dispatcher));
    }
}
