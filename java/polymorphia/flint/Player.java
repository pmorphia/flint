package polymorphia.flint;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.level.ServerPlayer;

/** A player. The same object stands for them after a respawn, when the game replaces its own. */
public final class Player extends Entity {
    private static final Map<UUID, Player> known = new ConcurrentHashMap<>();
    private ServerPlayer last;

    private Player(ServerPlayer player) {
        super(player);
        last = player;
    }

    static Player of(ServerPlayer player) {
        var p = known.computeIfAbsent(player.getUUID(), id -> new Player(player));
        p.last = player;
        return p;
    }

    static void forget(UUID id) {
        known.remove(id);
    }

    @Override
    ServerPlayer get() {
        var current = Flint.server == null ? null : Flint.server.getPlayerList().getPlayer(last.getUUID());
        if (current != null)
            last = current;
        return last;
    }
}
