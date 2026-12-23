package polymorphia.flint;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * `flint client --hidden FILE`: the game loads without its window and waits, paused, until the file says "show".
 * Until then the file has the id of the process that asked for it; the game does not outlive that one.
 */
public final class Hidden {
    private static final Path file = System.getProperty("flint.hidden") == null ? null : Path.of(System.getProperty("flint.hidden"));
    private static final List<UUID> joined = new ArrayList<>();
    private static volatile boolean waiting = file != null;
    public static volatile boolean ready;
    private static volatile long landed;

    private Hidden() {}

    public static boolean waiting() {
        return waiting;
    }

    /** Another piece of land is there. */
    static void landed() {
        landed = System.nanoTime();
    }

    /** Whether all the land around the player is made: a paused game makes no more of it. */
    static boolean settled() {
        return System.nanoTime() - landed > 1_500_000_000L;
    }

    /** Looks at the file. True once, when the window should be shown. */
    static boolean asked() {
        if (!waiting || !read().equals("show"))
            return false;
        waiting = false;
        return true;
    }

    /** Whether nobody is left to ask for the window. */
    static boolean abandoned() {
        var owner = read();
        return waiting && (owner.isEmpty() || owner.chars().allMatch(Character::isDigit)
                && !ProcessHandle.of(Long.parseLong(owner)).map(ProcessHandle::isAlive).orElse(false));
    }

    private static String read() {
        try {
            return Files.readString(file).strip();
        } catch (java.io.IOException e) {
            return "";
        }
    }

    /** Players who join a hidden game have not seen it yet: mods hear of them when the window is there. */
    static boolean postpone(ServerPlayer player) {
        if (!waiting)
            return false;
        joined.add(player.getUUID());
        return true;
    }

    static void welcome(MinecraftServer server) {
        if (waiting || joined.isEmpty())
            return;
        var ids = List.copyOf(joined);
        joined.clear();
        for (var id : ids)
            if (server.getPlayerList().getPlayer(id) instanceof ServerPlayer player)
                Events.fire("join", Player.of(player));
    }
}
