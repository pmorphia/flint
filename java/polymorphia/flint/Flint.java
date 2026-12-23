package polymorphia.flint;

import com.google.gson.JsonPrimitive;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import polymorphia.flint.mixin.BlockAccess;
import polymorphia.flint.mixin.StateAccess;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.fabricmc.api.EnvType;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.biome.v1.ModificationPhase;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.commands.arguments.item.ItemParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.numbers.BlankFormat;
import net.minecraft.network.protocol.game.ClientboundSetDisplayObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetScorePacket;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;
import org.slf4j.LoggerFactory;

/**
 * Everything flint.fw offers. flint.fw is generated from this file (tools/bindings.fw): a public
 * static method becomes a Flywheel function, its comment the function's documentation, `[x = 1]`
 * in the comment a default argument, and `// == Title ==` a heading.
 */
public final class Flint {
    static MinecraftServer server;
    static final Map<String, Handler> keys = new HashMap<>();

    private Flint() {}

    // Shared helpers -----------------------------------------------------------------------------

    private static MinecraftServer server() {
        if (server == null)
            throw new IllegalStateException("the server is not running yet: do this in an event such as 'start'");
        return server;
    }

    private static Identifier id(String name) {
        var id = Identifier.tryParse(name);
        if (id == null)
            throw new IllegalArgumentException("'" + name + "' is not an id (lower-case letters, digits, _ and -)");
        return id;
    }

    private static <T> T known(Registry<T> registry, String name, String what) {
        return registry.getOptional(id(name))
                .orElseThrow(() -> new IllegalArgumentException("unknown " + what + " '" + name + "'"));
    }

    private static <T> Holder<T> holder(Registry<T> registry, String name, String what) {
        return registry.wrapAsHolder(known(registry, name, what));
    }

    static String name(BlockState state) {
        return BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
    }

    private static BlockState state(String block) {
        try {
            return BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK, block, false).blockState();
        } catch (CommandSyntaxException e) {
            throw new IllegalArgumentException("unknown block '" + block + "': " + e.getMessage());
        }
    }

    private static ItemStack items(String item, long count) {
        try {
            var reader = new StringReader(item);
            var parsed = new ItemParser(server().registryAccess()).parse(reader);
            if (reader.canRead())
                throw new IllegalArgumentException("unexpected '" + reader.getRemaining() + "' in item '" + item + "'");
            var stack = parsed.createItemStack(1);
            stack.setCount(Math.toIntExact(count));
            return stack;
        } catch (CommandSyntaxException e) {
            throw new IllegalArgumentException("unknown item '" + item + "': " + e.getMessage());
        }
    }

    private static LivingEntity living(Entity entity) {
        if (entity.get() instanceof LivingEntity living)
            return living;
        throw new IllegalArgumentException(entity + " is not a living entity");
    }

    private static int ticks(double seconds) {
        return (int) Math.max(1, Math.round(seconds * 20));
    }

    private static void command(CommandSourceStack source, String line) {
        server().getCommands().performPrefixedCommand(source, line);
    }

    private static void quietly(World world, String line) {
        command(server().createCommandSourceStack().withLevel(world.level).withSuppressedOutput(), line);
    }

    // == Events and time ==

    /** Calls a function of your mod when something happens: `flint.on("join", "welcome")` calls
     * `function welcome(flint.Player player)`. The function may leave out parameters from the
     * end. Where the list says so, returning false stops the event. Events: start, stop, tick,
     * join, leave, chat, break_block, use_block, hit_block, place_block, shoot_block, use_item,
     * use_entity, attack, hurt, death, respawn, change_world, pickup_item, drop_item, craft,
     * consume, trade, open_container, close_container, take_item, put_item, jump, sleep, wake;
     * `flint docs events` lists their parameters. */
    public static void on(String event, String handler) {
        Events.on(event, handler);
    }

    /** Calls a function once, after some seconds. A string given as `data` is passed to it.
     * Returns a number for `cancel`. [data = ""] */
    public static long after(double seconds, String handler, String data) {
        return Events.schedule(ticks(seconds), 0, Handler.find(handler, String.class), data);
    }

    /** Calls a function again and again, every so many seconds (0.05 is every tick). Returns a
     * number for `cancel`. [data = ""] */
    public static long every(double seconds, String handler, String data) {
        return Events.schedule(ticks(seconds), ticks(seconds), Handler.find(handler, String.class), data);
    }

    /** Stops what `after` or `every` started. */
    public static void cancel(long task) {
        Events.cancel(task);
    }

    /** Whether a player may do something again: true at most once every so many seconds for each
     * name. `if flint.ready(player, "dash", 3.0) do` */
    public static boolean ready(Player player, String name, double seconds) {
        return Events.ready(player.get().getUUID() + "/" + Handler.callerMod() + "/" + name, seconds);
    }

    /** Ticks since the server started; there are 20 each second. */
    public static long tick() {
        return server().getTickCount();
    }

    // == Commands and keys ==

    /** Adds a command, described by one line: `flint.command("coins give <who:player>
     * <amount:int> [reason:text]", "give_coins")`. Plain words are subcommands, `<name:type>`
     * arguments, and `[name:type]` ones that may be left out: the function then gets "", 0, false,
     * or, for a player, the one who ran it. Types: int, number, bool, word,
     * text (the rest of the line), player, entity, item, block, place. The function gets the
     * player who ran it, then the arguments; without that first parameter the console can run it
     * too. A string it returns is shown as the reply. With `op=true` only operators may use it.
     * [op = false] */
    public static void command(String usage, String handler, boolean op) {
        Commands.add(usage, handler, op);
    }

    /** Runs any game command as the server, without the slash: `flint.run("time set day")`. */
    public static void run(String command) {
        command(server().createCommandSourceStack(), command);
    }

    /** Runs a command as a player, with that player's permissions and position. */
    public static void run_as(Player player, String command) {
        command(player.get().createCommandSourceStack(), command);
    }

    /** Adds a key, which players can change in the controls screen: `flint.key("dash", "r",
     * "dash")` calls `function dash(flint.Player player)` on the server. Keys are letters,
     * digits, and names such as space, f6, or left_shift. The mod must be on the client too. */
    public static void key(String name, String key, String handler) {
        var mod = Handler.callerMod();
        keys.put(mod + ":" + name, Handler.find(handler, Player.class));
        if (FabricLoader.getInstance().getEnvironmentType() == EnvType.CLIENT)
            Client.key(mod, name, key);
    }

    // == Messages ==

    /** Shows a message to one player. In every text, `&a` is green, `&c` red, `&l` bold, `&r`
     * plain, and so on (`flint docs colors`); `&&` is one &. */
    public static void tell(Player player, String message) {
        player.get().sendSystemMessage(Text.of(message));
    }

    /** Shows a message to everyone, and in the server's log. */
    public static void broadcast(String message) {
        server().getPlayerList().broadcastSystemMessage(Text.of(message), false);
    }

    /** Shows a short message above a player's hotbar. */
    public static void actionbar(Player player, String message) {
        player.get().sendOverlayMessage(Text.of(message));
    }

    /** Shows large text in the middle of a player's screen. [subtitle = ""] [seconds = 3.0] */
    public static void title(Player player, String title, String subtitle, double seconds) {
        var c = player.get().connection;
        c.send(new ClientboundSetTitlesAnimationPacket(10, ticks(seconds), 10));
        c.send(new ClientboundSetSubtitleTextPacket(Text.of(subtitle)));
        c.send(new ClientboundSetTitleTextPacket(Text.of(title)));
    }

    /** Shows a list at the right of a player's screen; `\n` separates its lines. Call it again
     * to change it. Empty lines remove it. */
    public static void sidebar(Player player, String title, String lines) {
        var c = player.get().connection;
        var board = new Scoreboard();
        var objective = new Objective(board, "flint", ObjectiveCriteria.DUMMY, Text.of(title),
                ObjectiveCriteria.RenderType.INTEGER, false, BlankFormat.INSTANCE);
        if (sidebars.remove(player.get().getUUID()))
            c.send(new ClientboundSetObjectivePacket(objective, ClientboundSetObjectivePacket.METHOD_REMOVE));
        if (lines.isEmpty())
            return;
        sidebars.add(player.get().getUUID());
        c.send(new ClientboundSetObjectivePacket(objective, ClientboundSetObjectivePacket.METHOD_ADD));
        c.send(new ClientboundSetDisplayObjectivePacket(DisplaySlot.SIDEBAR, objective));
        var parts = lines.split("\n");
        for (int i = 0; i < parts.length; i++)
            c.send(new ClientboundSetScorePacket("line" + i, "flint", parts.length - i,
                    Optional.of(Text.of(parts[i])), Optional.empty()));
    }

    static final Set<UUID> sidebars = new java.util.HashSet<>();

    /** Shows a bar at the top of a player's screen, filled from 0.0 to 1.0. Call it again with
     * the same name to change it. Colors: pink, blue, red, green, yellow, purple, white.
     * [color = "purple"] */
    public static void bossbar(Player player, String name, String text, double filled, String color) {
        var bar = bars.computeIfAbsent(player.get().getUUID() + "/" + name, k -> new ServerBossEvent(
                UUID.randomUUID(), Text.of(text), BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.PROGRESS));
        bar.setName(Text.of(text));
        bar.setProgress((float) Math.clamp(filled, 0, 1));
        bar.setColor(choice(BossEvent.BossBarColor.class, color, "color"));
        bar.addPlayer(player.get());
    }

    static final Map<String, ServerBossEvent> bars = new HashMap<>();

    /** Removes a bar that `bossbar` shows. */
    public static void remove_bossbar(Player player, String name) {
        var bar = bars.remove(player.get().getUUID() + "/" + name);
        if (bar != null)
            bar.removeAllPlayers();
    }

    /** Shows text at a place on a player's screen, in pixels from the top left. Empty text
     * removes it. Does nothing when that player's game does not have the mod. */
    public static void hud(Player player, String name, String text, long x, long y) {
        if (ServerPlayNetworking.canSend(player.get(), Net.Hud.TYPE))
            ServerPlayNetworking.send(player.get(),
                    new Net.Hud(Handler.callerMod() + "/" + name, text, (int) x, (int) y));
    }

    private static <T extends Enum<T>> T choice(Class<T> type, String name, String what) {
        for (var value : type.getEnumConstants())
            if (value.name().equalsIgnoreCase(name))
                return value;
        throw new IllegalArgumentException("unknown " + what + " '" + name + "'");
    }

    // == Players ==

    /** How many players are online. */
    public static long player_count() {
        return server().getPlayerList().getPlayerCount();
    }

    /** One of the online players, from 0 up to `player_count()` - 1. */
    public static Player player_at(long index) {
        return Player.of(server().getPlayerList().getPlayers().get(Math.toIntExact(index)));
    }

    /** Whether a player with this name is online. */
    public static boolean is_online(String name) {
        return server().getPlayerList().getPlayerByName(name) != null;
    }

    /** The online player with this name; an error when there is none (see `is_online`). */
    public static Player player(String name) {
        var p = server().getPlayerList().getPlayerByName(name);
        if (p == null)
            throw new IllegalArgumentException("no player named '" + name + "' is online");
        return Player.of(p);
    }

    /** Calls a function with every online player: `function(flint.Player player, string data)`.
     * [data = ""] */
    public static void each_player(String handler, String data) {
        var call = Handler.find(handler, Player.class, String.class);
        for (var p : List.copyOf(server().getPlayerList().getPlayers()))
            call.call(Player.of(p), data);
    }

    /** A player's unique id, which stays the same when they change their name. */
    public static String uuid(Player player) {
        return player.get().getUUID().toString();
    }

    /** Whether a player is an operator. */
    public static boolean is_op(Player player) {
        return server().getPlayerList().isOp(player.get().nameAndId());
    }

    /** Disconnects a player. [reason = "Kicked"] */
    public static void kick(Player player, String reason) {
        player.get().connection.disconnect(Text.of(reason));
    }

    /** A player's game mode: survival, creative, adventure, or spectator. */
    public static String gamemode(Player player) {
        return player.get().gameMode.getGameModeForPlayer().getName();
    }

    /** Changes a player's game mode. */
    public static void set_gamemode(Player player, String mode) {
        player.get().setGameMode(choice(GameType.class, mode, "game mode"));
    }

    /** How full a player is, from 0 to 20. */
    public static long food(Player player) {
        return player.get().getFoodData().getFoodLevel();
    }

    /** Sets how full a player is, from 0 to 20. */
    public static void set_food(Player player, long food) {
        player.get().getFoodData().setFoodLevel((int) Math.clamp(food, 0, 20));
    }

    /** A player's experience level. */
    public static long level(Player player) {
        return player.get().experienceLevel;
    }

    /** Adds experience levels, or takes them when negative. */
    public static void add_levels(Player player, long levels) {
        player.get().giveExperienceLevels(Math.toIntExact(levels));
    }

    /** Adds experience points. */
    public static void add_xp(Player player, long points) {
        player.get().giveExperiencePoints(Math.toIntExact(points));
    }

    /** Lets a player fly as in creative mode, or stops them. */
    public static void allow_flight(Player player, boolean allowed) {
        var abilities = player.get().getAbilities();
        abilities.mayfly = allowed;
        if (!allowed)
            abilities.flying = false;
        player.get().onUpdateAbilities();
    }

    /** The delay of a player's connection, in milliseconds. */
    public static long ping(Player player) {
        return player.get().connection.latency();
    }

    /** Plays a sound to one player, such as "block.note_block.pling". [volume = 1.0] [pitch = 1.0] */
    public static void play_sound(Player player, String sound, double volume, double pitch) {
        var p = player.get();
        p.connection.send(new net.minecraft.network.protocol.game.ClientboundSoundPacket(
                holder(BuiltInRegistries.SOUND_EVENT, sound, "sound"), SoundSource.MASTER,
                p.getX(), p.getY(), p.getZ(), (float) volume, (float) pitch, ThreadLocalRandom.current().nextLong()));
    }

    // == Items and inventories ==

    /** Makes a stack of items. The item may carry data as in /give:
     * `flint.stack("diamond_sword[enchantments={sharpness:5}]")`. [count = 1] */
    public static Stack stack(String item, long count) {
        return new Stack(items(item, count));
    }

    /** Gives a player items; what does not fit is dropped at their feet. [count = 1] */
    public static void give(Player player, String item, long count) {
        for (long left = count; left > 0;) {
            var stack = items(item, 1);
            stack.setCount((int) Math.min(left, stack.getMaxStackSize()));
            left -= stack.getCount();
            give_stack(player, new Stack(stack));
        }
    }

    /** Gives a player a stack made with `stack`. */
    public static void give_stack(Player player, Stack stack) {
        var copy = stack.stack.copy();
        if (!player.get().addItem(copy) && !copy.isEmpty())
            player.get().spawnAtLocation(player.level(), copy);
    }

    /** How many of an item a player carries. */
    public static long count_item(Player player, String item) {
        var wanted = known(BuiltInRegistries.ITEM, item, "item");
        var inventory = player.get().getInventory();
        long count = 0;
        for (int i = 0; i < inventory.getContainerSize(); i++)
            if (inventory.getItem(i).getItem() == wanted)
                count += inventory.getItem(i).getCount();
        return count;
    }

    /** Takes items from a player. Returns false, and takes nothing, when they have too few.
     * [count = 1] */
    public static boolean take(Player player, String item, long count) {
        if (count_item(player, item) < count)
            return false;
        var wanted = known(BuiltInRegistries.ITEM, item, "item");
        var inventory = player.get().getInventory();
        for (int i = 0; i < inventory.getContainerSize() && count > 0; i++)
            if (inventory.getItem(i).getItem() == wanted) {
                int taken = (int) Math.min(count, inventory.getItem(i).getCount());
                inventory.getItem(i).shrink(taken);
                count -= taken;
            }
        player.get().containerMenu.broadcastChanges();
        return true;
    }

    /** Empties a player's inventory. */
    public static void clear_inventory(Player player) {
        player.get().getInventory().clearContent();
        player.get().containerMenu.broadcastChanges();
    }

    /** The stack in a player's main hand. */
    public static Stack held(Player player) {
        return new Stack(player.get().getMainHandItem());
    }

    /** The id of a stack's item, such as "minecraft:stone"; "minecraft:air" for an empty one. */
    public static String item_id(Stack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.stack.getItem()).toString();
    }

    /** How many items a stack has. */
    public static long count(Stack stack) {
        return stack.stack.getCount();
    }

    /** Changes how many items a stack has; 0 removes it. */
    public static void set_count(Stack stack, long count) {
        stack.stack.setCount(Math.toIntExact(count));
    }

    /** Renames a stack of items. */
    public static void rename(Stack stack, String name) {
        stack.stack.set(DataComponents.CUSTOM_NAME, Text.of("&r" + name));
    }

    /** Sets the lines under a stack's name; `\n` separates them. */
    public static void set_lore(Stack stack, String lines) {
        List<net.minecraft.network.chat.Component> lore = new ArrayList<>();
        for (var line : lines.split("\n"))
            lore.add(Text.of("&r&7" + line));
        stack.stack.set(DataComponents.LORE, new ItemLore(lore));
    }

    /** Makes a stack shine as if enchanted, or not. [shine = true] */
    public static void set_glint(Stack stack, boolean shine) {
        stack.stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, shine);
    }

    // == Menus ==

    /** Makes a chest-shaped menu of 1 to 6 rows of 9 slots. Put buttons in it with `button`, and
     * show it with `open`. */
    public static Menu menu(String title, long rows) {
        return new Menu(title, Math.toIntExact(rows));
    }

    /** Puts an item in a menu's slot (0 is the top left). A click calls the function, as
     * `function(flint.Player player, string data)`. [handler = ""] [data = ""] */
    public static void button(Menu menu, long slot, Stack stack, String handler, String data) {
        menu.put(Math.toIntExact(slot), stack.stack.copy(),
                handler.isEmpty() ? null : Handler.find(handler, Player.class, String.class), data);
    }

    /** Shows a menu to a player. */
    public static void open(Player player, Menu menu) {
        menu.open(player.get());
    }

    /** Closes the menu or chest a player has open. */
    public static void close(Player player) {
        player.get().closeContainer();
    }

    // == Entities (players too) ==

    /** The name of a player or other entity. */
    public static String name(Entity entity) {
        return entity.get().getName().getString();
    }

    /** What an entity is, such as "minecraft:zombie". */
    public static String kind(Entity entity) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(entity.get().getType()).toString();
    }

    /** Whether two values are the same entity. */
    public static boolean same(Entity a, Entity b) {
        return a.get() == b.get();
    }

    /** Whether an entity is a player. */
    public static boolean is_player(Entity entity) {
        return entity instanceof Player;
    }

    /** The player an entity is; an error when it is something else (see `is_player`). */
    public static Player as_player(Entity entity) {
        if (entity instanceof Player p)
            return p;
        throw new IllegalArgumentException(entity + " is not a player");
    }

    /** An entity's position, east. */
    public static double x(Entity entity) {
        return entity.get().getX();
    }

    /** An entity's height. */
    public static double y(Entity entity) {
        return entity.get().getY();
    }

    /** An entity's position, south. */
    public static double z(Entity entity) {
        return entity.get().getZ();
    }

    /** The direction an entity faces, in degrees: 0 is south, 90 west. */
    public static double yaw(Entity entity) {
        return entity.get().getYRot();
    }

    /** How far an entity looks down, in degrees: -90 is straight up. */
    public static double pitch(Entity entity) {
        return entity.get().getXRot();
    }

    /** The distance between two entities, in blocks. */
    public static double distance(Entity a, Entity b) {
        return a.get().distanceTo(b.get());
    }

    /** The world an entity is in. */
    public static World world(Entity entity) {
        return new World(entity.level());
    }

    /** The place (block) an entity stands at. */
    public static Place place_of(Entity entity) {
        return new Place(entity.level(), entity.get().blockPosition());
    }

    /** Moves an entity within its world. */
    public static void teleport(Entity entity, double x, double y, double z) {
        var e = entity.get();
        e.teleportTo(entity.level(), x, y, z, Set.of(), e.getYRot(), e.getXRot(), true);
    }

    /** Moves an entity to the middle of a place, in any world. */
    public static void teleport_to(Entity entity, Place place) {
        var e = entity.get();
        e.teleportTo(place.level, place.pos.getX() + 0.5, place.pos.getY(), place.pos.getZ() + 0.5, Set.of(),
                e.getYRot(), e.getXRot(), true);
    }

    /** Throws an entity: blocks per tick to the east, up, and to the south. */
    public static void launch(Entity entity, double x, double y, double z) {
        push(entity.get(), x, y, z);
    }

    /** Throws an entity the way it is looking. [up = 0.2] */
    public static void dash(Entity entity, double speed, double up) {
        var look = entity.get().getLookAngle();
        push(entity.get(), look.x * speed, look.y * speed + up, look.z * speed);
    }

    private static void push(net.minecraft.world.entity.Entity e, double x, double y, double z) {
        e.setDeltaMovement(x, y, z);
        if (e instanceof ServerPlayer p) // players move themselves: tell their game
            p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(p));
        else
            e.needsSync = true;
    }

    /** An entity's health; a player has 20. */
    public static double health(Entity entity) {
        return living(entity).getHealth();
    }

    /** The most health an entity can have. */
    public static double max_health(Entity entity) {
        return living(entity).getMaxHealth();
    }

    /** Sets an entity's health. */
    public static void set_health(Entity entity, double health) {
        living(entity).setHealth((float) health);
    }

    /** Restores an entity's health, feeds a player, and puts out fire. */
    public static void heal(Entity entity) {
        if (living(entity).isDeadOrDying())      // with health again, a dead player could not come back
            return;
        living(entity).setHealth(living(entity).getMaxHealth());
        entity.get().clearFire();
        if (entity instanceof Player p)
            p.get().getFoodData().setFoodLevel(20);
    }

    /** Hurts an entity. */
    public static void damage(Entity entity, double amount) {
        entity.get().hurtServer(entity.level(), entity.level().damageSources().generic(), (float) amount);
    }

    /** Kills an entity. */
    public static void kill(Entity entity) {
        entity.get().kill(entity.level());
    }

    /** Removes an entity without a death. Players cannot be removed (see `kick`). */
    public static void remove(Entity entity) {
        if (entity instanceof Player)
            throw new IllegalArgumentException("players cannot be removed; use kick");
        entity.get().discard();
    }

    /** Sets an entity on fire; 0 puts it out. */
    public static void burn(Entity entity, double seconds) {
        entity.get().setRemainingFireTicks((int) Math.round(seconds * 20));
    }

    /** Gives an entity a potion effect such as "speed". [seconds = 30.0] [level = 1] */
    public static void effect(Entity entity, String effect, double seconds, long level) {
        Holder<MobEffect> type = holder(BuiltInRegistries.MOB_EFFECT, effect, "effect");
        living(entity).addEffect(new MobEffectInstance(type, ticks(seconds), Math.toIntExact(level - 1)));
    }

    /** Whether an entity has a potion effect. */
    public static boolean has_effect(Entity entity, String effect) {
        return living(entity).hasEffect(holder(BuiltInRegistries.MOB_EFFECT, effect, "effect"));
    }

    /** Removes every potion effect. */
    public static void clear_effects(Entity entity) {
        living(entity).removeAllEffects();
    }

    /** Shows an entity's outline through walls, or not. */
    public static void set_glowing(Entity entity, boolean glowing) {
        entity.get().setGlowingTag(glowing);
    }

    /** Gives an entity a name that shows above it. */
    public static void set_name(Entity entity, String name) {
        entity.get().setCustomName(Text.of(name));
        entity.get().setCustomNameVisible(true);
    }

    /** Whether an entity is sneaking. */
    public static boolean is_sneaking(Entity entity) {
        return entity.get().isShiftKeyDown();
    }

    /** Whether an entity is sprinting. */
    public static boolean is_sprinting(Entity entity) {
        return entity.get().isSprinting();
    }

    /** Whether an entity stands on something. */
    public static boolean is_on_ground(Entity entity) {
        return entity.get().onGround();
    }

    /** Whether an entity looks at a block closer than `reach` blocks (see `looking_at`).
     * [reach = 5.0] */
    public static boolean sees_block(Entity entity, double reach) {
        return entity.get().pick(reach, 1, false).getType() == HitResult.Type.BLOCK;
    }

    /** The place an entity looks at: a block, or the air `reach` blocks away. [reach = 5.0] */
    public static Place looking_at(Entity entity, double reach) {
        return new Place(entity.level(), ((BlockHitResult) entity.get().pick(reach, 1, false)).getBlockPos());
    }

    /** Calls a function with every other entity closer than `radius` blocks, as
     * `function(flint.Entity entity, string data)`. [data = ""] */
    public static void each_near(Entity entity, double radius, String handler, String data) {
        var call = Handler.find(handler, Entity.class, String.class);
        var e = entity.get();
        for (var other : entity.level().getEntities(e, e.getBoundingBox().inflate(radius), o -> o.distanceTo(e) <= radius))
            call.call(Entity.of(other), data);
    }

    /** Calls a function with every entity in the box between two places, both included, as
     * `function(flint.Entity entity, string data)`. [data = ""] */
    public static void each_in(Place from, Place to, String handler, String data) {
        var call = Handler.find(handler, Entity.class, String.class);
        for (var e : from.level.getEntities((net.minecraft.world.entity.Entity) null, net.minecraft.world.phys.AABB.encapsulatingFullBlocks(from.pos, to.pos)))
            call.call(Entity.of(e), data);
    }

    /** An entity's unique id, which it keeps when the world is saved. For players see `uuid`. */
    public static String entity_id(Entity entity) {
        return entity.get().getUUID().toString();
    }

    /** The items of an item that lies in the world; an error when the entity is something else. */
    public static Stack stack_of(Entity entity) {
        if (entity.get() instanceof net.minecraft.world.entity.item.ItemEntity item)
            return new Stack(item.getItem());
        throw new IllegalArgumentException(entity + " is not an item");
    }

    /** Marks an entity with a word, as /tag does. The world keeps it. */
    public static void add_tag(Entity entity, String tag) {
        entity.get().addTag(tag);
    }

    /** Whether an entity is marked with a word, by `add_tag` or /tag. */
    public static boolean has_tag(Entity entity, String tag) {
        return entity.get().entityTags().contains(tag);
    }

    /** The name of the player who killed an entity, or was the last to fight it; "" when there is none. */
    public static String killer(Entity entity) {
        if (Events.hurting != null && Events.hurting.entity() == entity.get() && Events.hurting.by() instanceof ServerPlayer p)
            return p.getName().getString();
        return entity.get() instanceof LivingEntity e && e.getKillCredit() instanceof ServerPlayer p && p != e
                ? p.getName().getString() : "";
    }

    // == Worlds and blocks ==

    /** The main world. */
    public static World overworld() {
        return new World(server().overworld());
    }

    /** A world by its id: "overworld", "the_nether", "the_end", or a data pack's. */
    public static World world_named(String name) {
        var level = server().getLevel(ResourceKey.create(Registries.DIMENSION, id(name)));
        if (level == null)
            throw new IllegalArgumentException("unknown world '" + name + "'");
        return new World(level);
    }

    /** A world's id, such as "minecraft:overworld". */
    public static String world_id(World world) {
        return world.toString();
    }

    /** The place with these block coordinates. */
    public static Place place(World world, long x, long y, long z) {
        return new Place(world.level, new BlockPos(Math.toIntExact(x), Math.toIntExact(y), Math.toIntExact(z)));
    }

    /** The place some blocks away from another: east, up, south. */
    public static Place offset(Place place, long x, long y, long z) {
        return new Place(place.level, place.pos.offset(Math.toIntExact(x), Math.toIntExact(y), Math.toIntExact(z)));
    }

    /** The first free place above the ground here. */
    public static Place surface(Place place) {
        return new Place(place.level, place.level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, place.pos));
    }

    /** A place's block coordinate, east. */
    public static long place_x(Place place) {
        return place.pos.getX();
    }

    /** A place's height. */
    public static long place_y(Place place) {
        return place.pos.getY();
    }

    /** A place's block coordinate, south. */
    public static long place_z(Place place) {
        return place.pos.getZ();
    }

    /** The world a place is in. */
    public static World place_world(Place place) {
        return new World(place.level);
    }

    /** The id of the block at a place, such as "minecraft:stone". */
    public static String block_at(Place place) {
        return name(place.level.getBlockState(place.pos));
    }

    /** The block at a place with its states, as `set_block` takes it: "minecraft:oak_log[axis=x]". */
    public static String block_state(Place place) {
        return BlockStateParser.serialize(place.level.getBlockState(place.pos));
    }

    /** How much redstone power reaches a place from around it, from 0 to 15. */
    public static long power(Place place) {
        return place.level.getBestNeighborSignal(place.pos);
    }

    /** Whether the chest, barrel, or other container at a place has nothing in it; false when there is no container. */
    public static boolean is_empty(Place place) {
        return place.level.getBlockEntity(place.pos) instanceof net.minecraft.world.Container c && c.isEmpty();
    }

    /** Puts a block at a place. States are written as in /setblock: "oak_log[axis=x]". */
    public static void set_block(Place place, String block) {
        place.level.setBlockAndUpdate(place.pos, state(block));
    }

    /** Breaks the block at a place. [drops = true] */
    public static void break_block(Place place, boolean drops) {
        place.level.destroyBlock(place.pos, drops);
    }

    /** Fills the box between two places with a block, at most 1000000. Returns how many changed. */
    public static long fill(Place from, Place to, String block) {
        long size = 1;
        for (int d : new int[] {from.pos.getX() - to.pos.getX(), from.pos.getY() - to.pos.getY(), from.pos.getZ() - to.pos.getZ()})
            size *= Math.abs((long) d) + 1;
        if (size > 1_000_000)
            throw new IllegalArgumentException("fill of " + size + " blocks is over the limit of 1000000");
        var state = state(block);
        long changed = 0;
        for (var pos : BlockPos.betweenClosed(from.pos, to.pos))
            if (from.level.setBlock(pos, state, Block.UPDATE_CLIENTS))
                changed++;
        return changed;
    }

    /** Creates an entity such as "zombie" at a place. */
    public static Entity spawn(String kind, Place place) {
        var entity = known(BuiltInRegistries.ENTITY_TYPE, kind, "entity")
                .spawn(place.level, place.pos, EntitySpawnReason.COMMAND);
        if (entity == null)
            throw new IllegalArgumentException("cannot spawn '" + kind + "' here");
        return Entity.of(entity);
    }

    /** Drops a stack at a place. */
    public static void drop(Place place, Stack stack) {
        place.level.addFreshEntity(new ItemEntity(place.level, place.pos.getX() + 0.5, place.pos.getY() + 0.5,
                place.pos.getZ() + 0.5, stack.stack.copy()));
    }

    /** Makes an explosion; TNT has power 4. [power = 4.0] [breaks = true] */
    public static void explode(Place place, double power, boolean breaks) {
        place.level.explode(null, place.pos.getX() + 0.5, place.pos.getY() + 0.5, place.pos.getZ() + 0.5, (float) power,
                breaks ? Level.ExplosionInteraction.TNT : Level.ExplosionInteraction.NONE);
    }

    /** Strikes lightning. */
    public static void lightning(Place place) {
        spawn("lightning_bolt", place);
    }

    /** Shows particles such as "heart" or "flame" around a place. [count = 10] [spread = 0.5] */
    public static void particles(Place place, String particle, long count, double spread) {
        if (!(known(BuiltInRegistries.PARTICLE_TYPE, particle, "particle") instanceof ParticleOptions options))
            throw new IllegalArgumentException("particle '" + particle + "' needs options; use flint.run(\"particle ...\")");
        place.level.sendParticles(options, place.pos.getX() + 0.5, place.pos.getY() + 0.5, place.pos.getZ() + 0.5,
                Math.toIntExact(count), spread, spread, spread, 0);
    }

    /** Plays a sound at a place, for everyone near it. [volume = 1.0] [pitch = 1.0] */
    public static void sound(Place place, String sound, double volume, double pitch) {
        SoundEvent event = known(BuiltInRegistries.SOUND_EVENT, sound, "sound");
        place.level.playSound(null, place.pos, event, SoundSource.BLOCKS, (float) volume, (float) pitch);
    }

    /** The time of day in ticks: 0 is sunrise, 6000 noon, 18000 midnight. */
    public static long time(World world) {
        return world.level.getDefaultClockTime() % 24000;
    }

    /** Sets the time of day: ticks, or "day", "noon", "night", "midnight". */
    public static void set_time(World world, String time) {
        quietly(world, "time set " + time);
    }

    /** Whether it rains or snows. */
    public static boolean is_raining(World world) {
        return world.level.isRaining();
    }

    /** Changes the weather: "clear", "rain", or "thunder". */
    public static void set_weather(World world, String weather) {
        quietly(world, "weather " + weather);
    }

    /** The world's seed. */
    public static long seed(World world) {
        return world.level.getSeed();
    }

    /** Where new players start in the world. */
    public static Place world_spawn(World world) {
        return new Place(world.level, world.level.getRespawnData().pos());
    }

    // == New items and blocks ==
    // Declared at the top level. A texture assets/textures/item/ruby.png (or block/) is all a new
    // item or block needs: the flint command writes its model, name, and drops.

    private static final Map<String, List<Item>> content = new LinkedHashMap<>();

    private static Item add(String name, Item.Properties properties, Block block) {
        if (server != null)
            throw new IllegalStateException("items and blocks are declared at the top level, before the server starts");
        var mod = Handler.callerMod();
        var key = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(mod, name));
        properties.setId(key);
        var item = Registry.register(BuiltInRegistries.ITEM, key,
                block == null ? new Item(properties) : new BlockItem(block, properties.useBlockDescriptionPrefix()));
        content.computeIfAbsent(mod, m -> { // the mod's own tab in the creative inventory
            List<Item> items = new ArrayList<>();
            var title = FabricLoader.getInstance().getModContainer(m).map(c -> c.getMetadata().getName()).orElse(m);
            var tab = ResourceKey.create(Registries.CREATIVE_MODE_TAB, Identifier.fromNamespaceAndPath(m, "items"));
            Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, tab, FabricCreativeModeTab.builder()
                    .title(Text.of(title)).icon(() -> new ItemStack(items.get(0))).build());
            // Each is put before the ones already there, so from last to first.
            CreativeModeTabEvents.modifyOutputEvent(tab).register(output -> items.reversed().forEach(output::prepend));
            return items;
        }).add(item);
        return item;
    }

    /** Adds an item. `flint.item("ruby")` is "yourmod:ruby" in the game. [stack = 64] */
    public static void item(String name, long stack) {
        add(name, new Item.Properties().stacksTo(Math.toIntExact(stack)), null);
    }

    /** Adds something to eat, which fills up to 20. [saturation = 0.6] [always = false] */
    public static void food_item(String name, long food, double saturation, boolean always) {
        var eaten = new FoodProperties.Builder().nutrition(Math.toIntExact(food)).saturationModifier((float) saturation);
        add(name, new Item.Properties().food((always ? eaten.alwaysEdible() : eaten).build()), null);
    }

    /** Adds a tool: a sword, pickaxe, axe, shovel, or hoe, as strong as wood, stone, copper,
     * iron, gold, diamond, or netherite. `flint.tool("ruby_sword", "sword", "diamond")` */
    public static void tool(String name, String kind, String strength) {
        var m = switch (strength) {
            case "wood" -> ToolMaterial.WOOD;
            case "stone" -> ToolMaterial.STONE;
            case "copper" -> ToolMaterial.COPPER;
            case "iron" -> ToolMaterial.IRON;
            case "gold" -> ToolMaterial.GOLD;
            case "diamond" -> ToolMaterial.DIAMOND;
            case "netherite" -> ToolMaterial.NETHERITE;
            default -> throw new IllegalArgumentException("unknown tool strength '" + strength + "'");
        };
        var p = new Item.Properties();
        add(name, switch (kind) {
            case "sword" -> p.sword(m, 3, -2.4f);
            case "pickaxe" -> p.pickaxe(m, 1, -2.8f);
            case "axe" -> p.axe(m, 6, -3.1f);
            case "shovel" -> p.shovel(m, 1.5f, -3);
            case "hoe" -> p.hoe(m, -2, -1);
            default -> throw new IllegalArgumentException("unknown tool '" + kind + "' (sword, pickaxe, axe, shovel, hoe)");
        }, null);
    }

    /** Adds a block and its item. Stone has hardness 1.5 and resistance 6; light is 0 to 15.
     * [hardness = 1.5] [resistance = 6.0] [light = 0] */
    public static void block(String name, double hardness, double resistance, long light) {
        var key = ResourceKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath(Handler.callerMod(), name));
        var block = Registry.register(BuiltInRegistries.BLOCK, key, new Block(BlockBehaviour.Properties.of()
                .setId(key).strength((float) hardness, (float) resistance).lightLevel(s -> (int) light)));
        add(name, new Item.Properties(), block);
    }

    /** Changes a kind of block everywhere, also the game's own: `flint.change_block("stone", "hardness",
     * 3.0)`. What can change: hardness (-1 cannot be broken), resistance (against explosions), light
     * (0 to 15), friction (0.6 for most, 0.98 for ice), speed and jump (1 is normal) of those who
     * stand on it. Call it while the mod loads, not in a handler. Blocks that are in a world already
     * give their new light once something changes beside them. */
    public static void change_block(String block, String what, double value) {
        if (server != null)
            throw new IllegalStateException("change_block works while the mod loads: call it outside of functions");
        var kind = known(BuiltInRegistries.BLOCK, block, "block");
        var all = (BlockAccess) kind;
        float number = (float) value;
        switch (what) {
            case "hardness" -> kind.getStateDefinition().getPossibleStates().forEach(s -> ((StateAccess) (Object) s).flint$hardness(number));
            case "light" -> {
                if (value < 0 || value > 15)
                    throw new IllegalArgumentException("light goes from 0 to 15, not " + value);
                kind.getStateDefinition().getPossibleStates().forEach(s -> ((StateAccess) (Object) s).flint$light((int) value));
            }
            case "resistance" -> all.flint$resistance(number);
            case "friction" -> all.flint$friction(number);
            case "speed" -> all.flint$speed(number);
            case "jump" -> all.flint$jump(number);
            default -> throw new IllegalArgumentException("a block has no '" + what
                    + "' to change: use hardness, resistance, light, friction, speed, or jump");
        }
    }

    /** Calls `function(flint.Player player, flint.Stack stack)` when a player right-clicks with
     * this item in hand: `flint.when_used("mymod:wand", "cast")`. */
    public static void when_used(String item, String handler) {
        Events.whenUsed(id(item), Handler.find(handler, Player.class, Stack.class));
    }

    // == Saved values and settings ==

    private static JsonPrimitive saved(String name) {
        return Store.values(Handler.callerMod()).get(name) instanceof JsonPrimitive p ? p : null;
    }

    private static void save(String name, JsonPrimitive value) {
        Store.values(Handler.callerMod()).add(name, value);
        Store.change(Handler.callerMod());
    }

    /** Keeps a text in the world's files, across restarts. For one value per player, put
     * `flint.uuid(player)` in the name. */
    public static void save_text(String name, String value) {
        save(name, new JsonPrimitive(value));
    }

    /** Reads what `save_text` kept. [fallback = ""] */
    public static String load_text(String name, String fallback) {
        var v = saved(name);
        return v == null ? fallback : v.getAsString();
    }

    /** Keeps a whole number in the world's files. */
    public static void save_int(String name, long value) {
        save(name, new JsonPrimitive(value));
    }

    /** Reads what `save_int` kept. [fallback = 0] */
    public static long load_int(String name, long fallback) {
        var v = saved(name);
        return v == null ? fallback : v.getAsLong();
    }

    /** Keeps a number in the world's files. */
    public static void save_number(String name, double value) {
        save(name, new JsonPrimitive(value));
    }

    /** Reads what `save_number` kept. [fallback = 0.0] */
    public static double load_number(String name, double fallback) {
        var v = saved(name);
        return v == null ? fallback : v.getAsDouble();
    }

    /** Keeps true or false in the world's files. */
    public static void save_bool(String name, boolean value) {
        save(name, new JsonPrimitive(value));
    }

    /** Reads what `save_bool` kept. [fallback = false] */
    public static boolean load_bool(String name, boolean fallback) {
        var v = saved(name);
        return v == null ? fallback : v.getAsBoolean();
    }

    /** Whether a value is saved under this name. */
    public static boolean is_saved(String name) {
        return saved(name) != null;
    }

    /** Forgets a saved value. */
    public static void forget(String name) {
        Store.values(Handler.callerMod()).remove(name);
        Store.change(Handler.callerMod());
    }

    private static <T> T setting(String name, Object fallback, String help, java.util.function.Function<String, T> read) {
        var mod = Handler.callerMod();
        var value = Store.setting(mod, name, String.valueOf(fallback), help);
        try {
            return read.apply(value);
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("setting '" + name + "' in config/" + mod + ".cw cannot be '" + value + "'");
        }
    }

    /** A whole number that server owners can change in config/yourmod.cw, which is written with
     * this value the first time. [help = ""] */
    public static long setting_int(String name, long fallback, String help) {
        return setting(name, fallback, help, Long::parseLong);
    }

    /** A number that server owners can change (see `setting_int`). [help = ""] */
    public static double setting_number(String name, double fallback, String help) {
        return setting(name, fallback, help, Double::parseDouble);
    }

    /** A text that server owners can change (see `setting_int`). [help = ""] */
    public static String setting_text(String name, String fallback, String help) {
        return setting(name, fallback, help, v -> v);
    }

    /** True or false, for server owners to change (see `setting_int`). [help = ""] */
    public static boolean setting_bool(String name, boolean fallback, String help) {
        return setting(name, fallback, help, v -> switch (v.toLowerCase()) {
            case "true", "yes", "on" -> true;
            case "false", "no", "off" -> false;
            default -> throw new IllegalArgumentException(v);
        });
    }

    // == Text ==

    /** The whole number a text says, or `fallback` when it says none. [fallback = 0] */
    public static long to_int(String text, long fallback) {
        try {
            return Long.parseLong(text.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    /** The number a text says, or `fallback` when it says none. [fallback = 0.0] */
    public static double to_number(String text, double fallback) {
        try {
            return Double.parseDouble(text.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    /** How many characters a text has. */
    public static long length(String text) {
        return text.codePointCount(0, text.length());
    }

    /** Whether a text has another in it. */
    public static boolean contains(String text, String part) {
        return text.contains(part);
    }

    /** Whether a text starts with another. */
    public static boolean starts_with(String text, String start) {
        return text.startsWith(start);
    }

    /** A text in lower case. */
    public static String lower(String text) {
        return text.toLowerCase(java.util.Locale.ROOT);
    }

    /** A text in upper case. */
    public static String upper(String text) {
        return text.toUpperCase(java.util.Locale.ROOT);
    }

    /** A text with every `old` replaced. */
    public static String replace(String text, String old, String by) {
        return text.replace(old, by);
    }

    /** One of the parts of a text between separators, from 0: `flint.part("a,b,c", ",", 1)` is
     * "b". Empty when there are not so many. With `part_count`, this walks through a list kept in
     * one text. */
    public static String part(String text, String separator, long index) {
        var parts = text.split(java.util.regex.Pattern.quote(separator), -1);
        return index >= 0 && index < parts.length ? parts[(int) index] : "";
    }

    /** How many parts a text has (see `part`); an empty text has none. */
    public static long part_count(String text, String separator) {
        return text.isEmpty() ? 0 : text.split(java.util.regex.Pattern.quote(separator), -1).length;
    }

    // == Tests ==

    /** Fails the running test when the condition is false. `flint test` starts a server and calls
     * every function of tests.fw (or of the mod) whose name starts with `test_`.
     * [message = "expected to be true"] */
    public static void expect(boolean condition, String message) {
        if (!condition)
            throw new AssertionError(message);
    }

    /** Fails the running test when two texts differ; write other values as "{value}". */
    public static void expect_equal(String actual, String expected) {
        if (!actual.equals(expected))
            throw new AssertionError("expected \"" + expected + "\" but got \"" + actual + "\"");
    }

    /** A pretend player at the spawn point with an empty inventory, for tests. A test function
     * with a `flint.Player` parameter is given one. [name = "Tester"] */
    public static Player test_player(String name) {
        return Tests.player(name);
    }

    // == Server and utilities ==

    /** Writes a line to the log under the mod's name. (`print` does too.) */
    public static void log(String message) {
        LoggerFactory.getLogger(Handler.callerMod()).info(message);
    }

    /** Writes a warning to the log. */
    public static void warn(String message) {
        LoggerFactory.getLogger(Handler.callerMod()).warn(message);
    }

    /** Stops the server, saving the world. */
    public static void stop_server() {
        server().halt(false);
    }

    /** Whether the game runs from `flint server`, `client`, `play`, or `dev`. */
    public static boolean is_development() {
        return Boolean.getBoolean("flint.development");
    }

    /** Keeps an entity from appearing in the world by itself, in every biome. Commands, spawn eggs,
     * spawners, and mods still make it. Call it while the mod loads, not in a handler. */
    public static void stop_spawns(String entity) {
        if (server != null)
            throw new IllegalStateException("stop_spawns works while the mod loads: call it outside of functions");
        var type = known(BuiltInRegistries.ENTITY_TYPE, entity, "entity");
        BiomeModifications.create(Identifier.fromNamespaceAndPath("flint", "stop_spawns/" + stopped++))
                .add(ModificationPhase.REMOVALS, BiomeSelectors.all(),
                        context -> context.getMobSpawnSettings().removeSpawnsOfEntityType(type));
    }

    private static int stopped;

    /** Whether another mod is installed, by its id. */
    public static boolean has_mod(String mod) {
        return FabricLoader.getInstance().isModLoaded(mod);
    }

    /** The running game version, such as "26.4.1". */
    public static String game_version() {
        return FabricLoader.getInstance().getModContainer("minecraft").orElseThrow().getMetadata().getVersion().getFriendlyString();
    }

    /** How long a tick takes, in milliseconds; over 50 the server falls behind. */
    public static double tick_time() {
        return server().getAverageTickTimeNanos() / 1e6;
    }

    /** A random whole number from `low` to `high`, both included. */
    public static long random_int(long low, long high) {
        return low + ThreadLocalRandom.current().nextLong(high - low + 1);
    }

    /** A random number from `low` up to `high`. */
    public static double random_number(double low, double high) {
        return low + ThreadLocalRandom.current().nextDouble() * (high - low);
    }

    /** True with this chance, from 0.0 (never) to 1.0 (always). */
    public static boolean chance(double chance) {
        return ThreadLocalRandom.current().nextDouble() < chance;
    }

    /** One of the texts separated by `|`, at random: `flint.pick("red|green|blue")`. */
    public static String pick(String choices) {
        var parts = choices.split("\\|", -1);
        return parts[ThreadLocalRandom.current().nextInt(parts.length)];
    }

    /** "ruby_sword" as people read it: "Ruby Sword". */
    public static String pretty(String id) {
        return Text.title(id);
    }
}
