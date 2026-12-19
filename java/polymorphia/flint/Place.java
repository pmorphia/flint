package polymorphia.flint;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/** The position of one block in a world. */
public final class Place {
    final ServerLevel level;
    final BlockPos pos;

    Place(ServerLevel level, BlockPos pos) {
        this.level = level;
        this.pos = pos.immutable();
    }

    @Override
    public String toString() {
        return pos.getX() + " " + pos.getY() + " " + pos.getZ();
    }
}
