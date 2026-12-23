package polymorphia.flint;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.entity.event.v1.EntitySleepEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityLevelChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;

/** Forwards the game's events to the functions mods name. */
final class Events {
    /** The events and what their functions are given; docs/events.md describes them. */
    private static final Map<String, Class<?>[]> known = Map.ofEntries(
            event("start"), event("stop"), event("tick"),
            event("join", Player.class), event("leave", Player.class),
            event("chat", Player.class, String.class),
            event("break_block", Player.class, Place.class, String.class),
            event("use_block", Player.class, Place.class, String.class),
            event("use_item", Player.class, Stack.class),
            event("use_entity", Player.class, Entity.class),
            event("attack", Player.class, Entity.class),
            event("hurt", Entity.class, double.class, String.class),
            event("death", Entity.class, String.class),
            event("respawn", Player.class),
            event("change_world", Player.class, World.class),
            event("hit_block", Player.class, Place.class, String.class),
            event("place_block", Player.class, Place.class, String.class),
            event("shoot_block", Player.class, Place.class, String.class, Entity.class),
            event("pickup_item", Player.class, Stack.class, Entity.class),
            event("drop_item", Player.class, Stack.class, Entity.class),
            event("craft", Player.class, Stack.class),
            event("consume", Player.class, Stack.class),
            event("trade", Player.class, Entity.class, Stack.class),
            event("open_container", Player.class, Place.class, String.class),
            event("close_container", Player.class, Place.class, String.class),
            event("take_item", Player.class, Place.class, Stack.class),
            event("put_item", Player.class, Place.class, Stack.class),
            event("jump", Player.class),
            event("sleep", Player.class), event("wake", Player.class));
    private static final Map<String, List<Handler>> handlers = new HashMap<>();
    private static final Map<Identifier, List<Handler>> used = new HashMap<>();

    private record Task(long id, long due, int period, Handler handler, String data) {}

    private static final List<Task> tasks = new ArrayList<>();
    private static final Map<String, Long> cooldowns = new HashMap<>();
    private static long nextTask = 1, now;

    /** Who is being hurt, and by whom: the game itself only remembers it afterwards. */
    record Hurt(net.minecraft.world.entity.Entity entity, net.minecraft.world.entity.Entity by) {}

    static Hurt hurting;

    private static Map.Entry<String, Class<?>[]> event(String name, Class<?>... types) {
        return Map.entry(name, types);
    }

    static void on(String event, String function) {
        var types = known.get(event);
        if (types == null)
            throw new IllegalArgumentException("unknown event '" + event + "'; there are "
                    + String.join(", ", new java.util.TreeSet<>(known.keySet())));
        handlers.computeIfAbsent(event, e -> new ArrayList<>()).add(Handler.find(function, types));
    }

    static void whenUsed(Identifier item, Handler handler) {
        used.computeIfAbsent(item, i -> new ArrayList<>()).add(handler);
    }

    static boolean fire(String event, Object... arguments) {
        boolean allowed = true;
        for (var handler : handlers.getOrDefault(event, List.of()))
            allowed &= handler.allows(arguments);
        return allowed;
    }

    static boolean heard(String... events) {
        for (var event : events)
            if (handlers.containsKey(event))
                return true;
        return false;
    }

    static long schedule(int delay, int period, Handler handler, String data) {
        tasks.add(new Task(nextTask, now + delay, period, handler, data));
        return nextTask++;
    }

    static void cancel(long id) {
        tasks.removeIf(t -> t.id == id);
    }

    static boolean ready(String key, double seconds) {
        if (cooldowns.getOrDefault(key, 0L) > now)
            return false;
        cooldowns.put(key, now + Math.round(seconds * 20));
        return true;
    }

    private static void tick() {
        now++;
        for (var task : List.copyOf(tasks)) {
            if (task.due > now || !tasks.contains(task)) // an earlier one may have canceled it
                continue;
            tasks.remove(task);
            if (task.period > 0)
                tasks.add(new Task(task.id, now + task.period, task.period, task.handler, task.data));
            task.handler.call(task.data);
        }
        fire("tick");
        Watch.tick(Flint.server);
        if (now == 20 && System.getProperty("flint.test") != null)
            Tests.run(Flint.server, System.getProperty("flint.test"));
        if (now % 600 == 0)
            cooldowns.values().removeIf(until -> until <= now);
        // While a mod is made, what it saves can be read beside the game almost at once.
        if (now % (Flint.is_development() ? 20 : 600) == 0)
            Store.flush();
    }

    static void register() {
        ServerLifecycleEvents.SERVER_STARTING.register(server -> Flint.server = server);
        ServerLifecycleEvents.SERVER_STARTED.register(server -> fire("start"));
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            fire("stop");
            Store.close();
        });
        ServerLifecycleEvents.BEFORE_SAVE.register((server, flush, force) -> Store.flush());
        ServerChunkEvents.CHUNK_LOAD.register((level, chunk, generated) -> Hidden.landed());
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            Watch.clear();
            Flint.server = null;
            Flint.bars.clear();
            Flint.sidebars.clear();
            cooldowns.clear();
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            Hidden.welcome(server);
            tick();
        });
        ServerPlayerEvents.JOIN.register(player -> {
            if (!Hidden.postpone(player))
                fire("join", Player.of(player));
        });
        ServerPlayerEvents.LEAVE.register(player -> {
            Watch.leave(player);
            fire("leave", Player.of(player));
            Flint.sidebars.remove(player.getUUID());
            Flint.bars.keySet().removeIf(k -> k.startsWith(player.getUUID() + "/"));
            Player.forget(player.getUUID());
        });
        ServerPlayerEvents.AFTER_RESPAWN.register((old, player, alive) -> fire("respawn", Player.of(player)));
        ServerMessageEvents.ALLOW_CHAT_MESSAGE.register((message, player, type) ->
                fire("chat", Player.of(player), message.signedContent()));
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, entity) ->
                !(player instanceof ServerPlayer p)
                        || fire("break_block", Player.of(p), new Place(p.level(), pos), Flint.name(state)));
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (!(player instanceof ServerPlayer p) || hand != InteractionHand.MAIN_HAND)
                return InteractionResult.PASS;
            var pos = hit.getBlockPos();
            return fire("use_block", Player.of(p), new Place(p.level(), pos), Flint.name(level.getBlockState(pos)))
                    ? InteractionResult.PASS : InteractionResult.FAIL;
        });
        AttackBlockCallback.EVENT.register((player, level, hand, pos, direction) ->
                !(player instanceof ServerPlayer p)
                        || fire("hit_block", Player.of(p), new Place(p.level(), pos), Flint.name(level.getBlockState(pos)))
                        ? InteractionResult.PASS : InteractionResult.FAIL);
        EntitySleepEvents.START_SLEEPING.register((entity, pos) -> {
            if (entity instanceof ServerPlayer p)
                fire("sleep", Player.of(p));
        });
        EntitySleepEvents.STOP_SLEEPING.register((entity, pos) -> {
            if (entity instanceof ServerPlayer p)
                fire("wake", Player.of(p));
        });
        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (!(player instanceof ServerPlayer p))
                return InteractionResult.PASS;
            var stack = p.getItemInHand(hand);
            if (stack.isEmpty())
                return InteractionResult.PASS;
            boolean allowed = fire("use_item", Player.of(p), new Stack(stack));
            for (var handler : used.getOrDefault(BuiltInRegistries.ITEM.getKey(stack.getItem()), List.of()))
                allowed &= handler.allows(Player.of(p), new Stack(stack));
            return allowed ? InteractionResult.PASS : InteractionResult.FAIL;
        });
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) ->
                !(player instanceof ServerPlayer p) || hand != InteractionHand.MAIN_HAND
                        || fire("use_entity", Player.of(p), Entity.of(entity))
                        ? InteractionResult.PASS : InteractionResult.FAIL);
        AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) ->
                !(player instanceof ServerPlayer p) || fire("attack", Player.of(p), Entity.of(entity))
                        ? InteractionResult.PASS : InteractionResult.FAIL);
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            var before = hurting;
            hurting = new Hurt(entity, source.getEntity());
            try {
                return fire("hurt", Entity.of(entity), (double) amount, source.getMsgId())
                        || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY); // /kill and the void always work
            } finally {
                hurting = before;
            }
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) ->
                fire("death", Entity.of(entity), source.getMsgId()));
        ServerEntityLevelChangeEvents.AFTER_PLAYER_CHANGE_LEVEL.register((player, from, to) ->
                fire("change_world", Player.of(player), new World(to)));
    }
}
