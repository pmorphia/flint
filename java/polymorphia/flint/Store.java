package polymorphia.flint;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.level.storage.LevelResource;

/** What mods keep: saved values (one JSON file per mod, in the world) and settings (config/). */
final class Store {
    private static final Gson gson = new GsonBuilder().setPrettyPrinting().create();
    private static final Map<String, JsonObject> saved = new HashMap<>();
    private static final java.util.Set<String> changed = new java.util.HashSet<>();
    private static final Map<String, Map<String, String>> settings = new HashMap<>();

    private static Path file(String mod) {
        if (Flint.server == null)
            throw new IllegalStateException("saved values belong to a world: use them after the server starts (the 'start' event)");
        return Flint.server.getWorldPath(LevelResource.ROOT).resolve("flint").resolve(mod + ".json");
    }

    static JsonObject values(String mod) {
        return saved.computeIfAbsent(mod, m -> {
            var path = file(m);
            try {
                return Files.exists(path) ? gson.fromJson(Files.readString(path), JsonObject.class) : new JsonObject();
            } catch (IOException e) {
                throw new IllegalStateException("cannot read " + path, e);
            }
        });
    }

    static void change(String mod) {
        changed.add(mod);
    }

    static void flush() {
        for (var mod : changed) {
            var path = file(mod);
            try { // written beside and renamed, so a crash never leaves half a file
                Files.createDirectories(path.getParent());
                var temporary = path.resolveSibling(mod + ".json.new");
                Files.writeString(temporary, gson.toJson(values(mod)));
                Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e) {
                throw new IllegalStateException("cannot write " + path, e);
            }
        }
        changed.clear();
    }

    static void close() {
        flush();
        saved.clear();
    }

    /** A setting of config/MOD.cw (Cogwheel: `> name = value` lines), added when it is missing. */
    static String setting(String mod, String name, String fallback, String help) {
        var path = FabricLoader.getInstance().getConfigDir().resolve(mod + ".cw");
        try {
            var values = settings.get(mod);
            if (values == null) {
                values = new LinkedHashMap<>();
                if (Files.exists(path))
                    for (var line : Files.readAllLines(path))
                        if (line.startsWith(">") && line.indexOf('=') > 0)
                            values.putIfAbsent(line.substring(1, line.indexOf('=')).trim(),
                                    line.substring(line.indexOf('=') + 1).trim());
                settings.put(mod, values);
            }
            if (!values.containsKey(name)) {
                values.put(name, fallback);
                Files.createDirectories(path.getParent());
                var text = Files.exists(path) ? Files.readString(path)
                        : "Settings of " + mod + ". Edit the fields after `>`; restart to apply them.\n\n# Settings\n";
                text += (text.endsWith("\n") ? "\n" : "\n\n") + (help.isEmpty() ? "" : help + "\n\n")
                        + "> " + name + " = " + fallback + "\n";
                Files.writeString(path, text);
            }
            return values.get(name);
        } catch (IOException e) {
            throw new IllegalStateException("cannot use " + path, e);
        }
    }
}
