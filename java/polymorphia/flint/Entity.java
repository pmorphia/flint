package polymorphia.flint;

import net.minecraft.server.level.ServerLevel;

/** Anything in a world: a mob, a dropped item, an arrow, or a player. */
public class Entity {
    private final net.minecraft.world.entity.Entity entity;

    Entity(net.minecraft.world.entity.Entity entity) {
        this.entity = entity;
    }

    static Entity of(net.minecraft.world.entity.Entity entity) {
        return entity instanceof net.minecraft.server.level.ServerPlayer p ? Player.of(p) : new Entity(entity);
    }

    net.minecraft.world.entity.Entity get() {
        return entity;
    }

    final ServerLevel level() {
        return (ServerLevel) get().level();
    }

    @Override
    public String toString() {
        return get().getName().getString();
    }
}
