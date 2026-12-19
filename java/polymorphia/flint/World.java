package polymorphia.flint;

import net.minecraft.server.level.ServerLevel;

/** One dimension: the overworld, the nether, the end, or one a data pack adds. */
public final class World {
    final ServerLevel level;

    World(ServerLevel level) {
        this.level = level;
    }

    @Override
    public String toString() {
        return level.dimension().identifier().toString();
    }
}
