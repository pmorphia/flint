package polymorphia.flint;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.LinkedHashMap;
import java.util.Map;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import org.lwjgl.sdl.SDLVideo;

/** The part that runs in the game client: keys and text on the screen. */
public final class Client implements ClientModInitializer {
    private static final Map<String, KeyMapping> keys = new LinkedHashMap<>();
    private static final Map<String, KeyMapping.Category> categories = new LinkedHashMap<>();
    private static final Map<String, Net.Hud> hud = new LinkedHashMap<>();

    private static boolean opened;
    private static int hiddenTicks, focusTicks = -1;

    static void key(String mod, String id, String key) {
        var code = InputConstants.getKey(key.contains(".") ? key : "key.keyboard." + key.toLowerCase().replace('_', '.'));
        var category = categories.computeIfAbsent(mod,
                m -> KeyMapping.Category.register(Identifier.fromNamespaceAndPath(m, "keys")));
        // The game shows a key's name, or the name itself when no language file translates it.
        keys.put(mod + ":" + id, KeyMappingHelper.registerKeyMapping(
                new KeyMapping(Text.title(id), code.getType(), code.getValue(), category)));
    }

    /** `flint client`: opens the world named by the property, making a creative one first. */
    private static void openWorld(Minecraft client, String name) {
        if (client.getLevelSource().levelExists(name)) {
            client.createWorldOpenFlows().openWorld(name, () -> {});
            return;
        }
        var settings = new LevelSettings(name, GameType.CREATIVE, LevelSettings.DifficultySettings.DEFAULT, true,
                WorldDataConfiguration.DEFAULT);
        var type = Identifier.parse(System.getProperty("flint.world.type", "flat"));
        var preset = ResourceKey.create(Registries.WORLD_PRESET, type);
        var seed = WorldOptions.parseSeed(System.getProperty("flint.world.seed", "")).orElseGet(WorldOptions::randomSeed);
        client.createWorldOpenFlows().createFreshLevel(name, settings, new WorldOptions(seed, !preset.equals(WorldPresets.FLAT), false),
                holders -> holders.lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(preset).value().createWorldDimensions(),
                client.gui.screen());
    }

    /** `flint client --hidden`: goes silent and pauses in the world, until the window is asked for. */
    private static void hide(Minecraft client) {
        if (focusTicks >= 0) {                   // shown: go on once the player is there
            if (client.isWindowActive() || focusTicks++ > 40) {
                focusTicks = -1;
                if (client.gui.screen() instanceof PauseScreen)
                    client.gui.setScreen(null);
            }
            return;
        }
        if (!Hidden.waiting())
            return;
        if (Hidden.asked()) {
            client.getWindow().show();
            SDLVideo.SDL_RaiseWindow(client.getWindow().handle());
            focusTicks = 0;
            return;
        }
        if (Hidden.abandoned()) {
            client.stop();
            return;
        }
        client.getSoundManager().stop();
        // Three seconds for the mod to set itself up.
        if (client.player != null && client.gui.screen() == null && ++hiddenTicks == 60) {
            Hidden.ready = true;
            System.out.println("[flint] ready, and hidden");
        }
        // A new world is finished first, but at some point it has to be good enough.
        if (hiddenTicks > 60)
            hiddenTicks++;
        if (hiddenTicks >= 60 && client.gui.screen() == null && (Hidden.settled() || hiddenTicks > 1200))
            client.gui.setScreen(new PauseScreen(false));
    }

    static void stop() {
        var client = Minecraft.getInstance();
        client.execute(client::stop);
    }

    @Override
    public void onInitializeClient() {
        var world = System.getProperty("flint.world");
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (world != null && !opened && client.gui.overlay() == null && client.gui.screen() instanceof TitleScreen) {
                opened = true;
                openWorld(client, world);
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(Client::hide);
        ClientTickEvents.END_CLIENT_TICK.register(client -> keys.forEach((id, key) -> {
            while (key.consumeClick())
                if (ClientPlayNetworking.canSend(Net.Key.TYPE))
                    ClientPlayNetworking.send(new Net.Key(id));
        }));
        ClientPlayNetworking.registerGlobalReceiver(Net.Hud.TYPE, (line, context) -> {
            if (line.text().isEmpty())
                hud.remove(line.id());
            else
                hud.put(line.id(), line);
        });
        ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> hud.clear());
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("flint", "hud"), graphics -> {
            var font = Minecraft.getInstance().font;
            for (var line : hud.values())
                graphics.text(font, Text.of(line.text()), line.x(), line.y(), 0xffffffff, true);
        });
    }
}
