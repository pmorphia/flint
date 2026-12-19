package polymorphia.flint;

import java.lang.reflect.InvocationTargetException;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.metadata.CustomValue;

/** Connects Flint to the game when it loads, then starts the mods made with it. */
public final class Main implements ModInitializer {
    @Override
    public void onInitialize() {
        Net.register();
        Events.register();
        CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> Commands.register(dispatcher));
        for (var mod : FabricLoader.getInstance().getAllMods())
            if (mod.getMetadata().getCustomValue("flint") instanceof CustomValue value)
                start(mod.getMetadata().getId(), value.getAsString());
    }

    /** Runs a mod's top-level code. `type` is the class that `flywheel --jar` made of it. */
    private static void start(String id, String type) {
        try {
            Class.forName(type).getMethod("start", String[].class).invoke(null, (Object) new String[0]);
        } catch (InvocationTargetException e) {
            throw new IllegalStateException("the mod " + id + " stopped while starting: " + e.getCause().getMessage(),
                    e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("the mod " + id + " cannot start; build it again with `flint build`", e);
        }
    }
}
