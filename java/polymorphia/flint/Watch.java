package polymorphia.flint;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import polymorphia.flint.mixin.PairAccess;

/** Events the game has no hook for: some are told by mixins, the others are seen by looking once a tick. */
public final class Watch {
    private static final class Open {
        final AbstractContainerMenu menu;
        final List<BlockEntity> blocks = new ArrayList<>();
        final List<Map<Item, ItemStack>> contents = new ArrayList<>();
        Map<Item, ItemStack> own;

        Open(AbstractContainerMenu menu) {
            this.menu = menu;
        }
    }

    private static final Map<UUID, Open> open = new HashMap<>();
    private static final Map<UUID, Integer> jumps = new HashMap<>();
    private static final Map<UUID, Map<Item, Integer>> dropped = new HashMap<>();

    private Watch() {}

    // What mixins tell ---------------------------------------------------------------------------

    public static void pickedUp(ServerPlayer player, ItemStack stack, net.minecraft.world.entity.Entity item) {
        Events.fire("pickup_item", Player.of(player), new Stack(stack), Entity.of(item));
    }

    public static void dropped(ServerPlayer player, net.minecraft.world.entity.item.ItemEntity item) {
        var stack = item.getItem().copy();
        if (stack.isEmpty())
            return;
        if (open.containsKey(player.getUUID()))
            dropped.computeIfAbsent(player.getUUID(), id -> new HashMap<>()).merge(stack.getItem(), stack.getCount(), Integer::sum);
        Events.fire("drop_item", Player.of(player), new Stack(stack), Entity.of(item));
    }

    public static void placed(ServerPlayer player, net.minecraft.core.BlockPos pos) {
        Events.fire("place_block", Player.of(player), new Place(player.level(), pos), Flint.name(player.level().getBlockState(pos)));
    }

    public static void shot(Projectile projectile, BlockHitResult hit) {
        if (projectile.getOwner() instanceof ServerPlayer player && projectile.level() instanceof net.minecraft.server.level.ServerLevel level)
            Events.fire("shoot_block", Player.of(player), new Place(level, hit.getBlockPos()),
                    Flint.name(level.getBlockState(hit.getBlockPos())), Entity.of(projectile));
    }

    public static void crafted(ServerPlayer player, ItemStack stack) {
        if (player.containerMenu instanceof net.minecraft.world.inventory.MerchantMenu) // the game counts trades too
            return;
        Events.fire("craft", Player.of(player), new Stack(stack));
    }

    public static void consumed(ServerPlayer player, ItemStack stack) {
        Events.fire("consume", Player.of(player), new Stack(stack));
    }

    public static void traded(ServerPlayer player, net.minecraft.world.entity.Entity with, ItemStack result) {
        Events.fire("trade", Player.of(player), Entity.of(with), new Stack(result));
    }

    // What is looked at --------------------------------------------------------------------------

    static void tick(MinecraftServer server) {
        if (server == null)
            return;
        boolean containers = Events.heard("open_container", "close_container", "take_item", "put_item");
        boolean jumping = Events.heard("jump");
        if (!containers && !jumping)
            return;
        for (var player : List.copyOf(server.getPlayerList().getPlayers())) {
            if (jumping) {
                int count = player.getStats().getValue(Stats.CUSTOM.get(Stats.JUMP));
                var before = jumps.put(player.getUUID(), count);
                if (before != null && count > before)
                    Events.fire("jump", Player.of(player));
            }
            if (containers)
                look(player);
        }
        dropped.clear();
    }

    private static void look(ServerPlayer player) {
        var now = open.get(player.getUUID());
        if (now != null) {
            compare(player, now);
            if (now.menu != player.containerMenu)
                close(player);
        }
        if (open.containsKey(player.getUUID()) || player.containerMenu == player.inventoryMenu)
            return;
        var seen = new Open(player.containerMenu);
        for (var slot : seen.menu.slots)
            add(seen.blocks, slot.container);
        if (seen.blocks.isEmpty())
            return;
        for (var block : seen.blocks)
            seen.contents.add(count((Container) block));
        seen.own = own(player);
        open.put(player.getUUID(), seen);
        tell("open_container", player, seen);
    }

    private static void add(List<BlockEntity> blocks, Container container) {
        if (container instanceof CompoundContainer) {
            add(blocks, ((PairAccess) container).flint$first());
            add(blocks, ((PairAccess) container).flint$second());
        } else if (container instanceof BlockEntity block && !blocks.contains(block))
            blocks.add(block);
    }

    private static void tell(String event, ServerPlayer player, Open what) {
        for (var block : what.blocks)
            if (block.getLevel() instanceof net.minecraft.server.level.ServerLevel level)
                Events.fire(event, Player.of(player), new Place(level, block.getBlockPos()), Flint.name(block.getBlockState()));
    }

    private static void close(ServerPlayer player) {
        var closed = open.remove(player.getUUID());
        if (closed != null)
            tell("close_container", player, closed);
    }

    static void leave(ServerPlayer player) {
        close(player);
        jumps.remove(player.getUUID());
    }

    static void clear() {
        open.clear();
        jumps.clear();
        dropped.clear();
    }

    private static Map<Item, ItemStack> count(Container container) {
        var out = new HashMap<Item, ItemStack>();
        for (int i = 0; i < container.getContainerSize(); i++)
            count(out, container.getItem(i));
        return out;
    }

    private static void count(Map<Item, ItemStack> out, ItemStack stack) {
        if (!stack.isEmpty())
            out.merge(stack.getItem(), stack.copy(), (a, b) -> a.copyWithCount(a.getCount() + b.getCount()));
    }

    private static Map<Item, ItemStack> own(ServerPlayer player) {
        var out = count(player.getInventory());
        count(out, player.containerMenu.getCarried());
        return out;
    }

    private static int of(Map<Item, ItemStack> all, Item item) {
        var stack = all.get(item);
        return stack == null ? 0 : stack.getCount();
    }

    /**
     * What went from a container to the one who looks into it, or the other way. Hoppers and other
     * players change containers too, so both sides must agree.
     */
    private static void compare(ServerPlayer player, Open seen) {
        var own = own(player);
        var thrown = dropped.getOrDefault(player.getUUID(), Map.of());
        record Move(BlockEntity block, ItemStack stack, boolean taken) {}
        var moves = new ArrayList<Move>();
        var gains = new HashMap<Item, Integer>();
        for (int i = 0; i < seen.blocks.size(); i++) {
            var block = seen.blocks.get(i);
            // A container that was broken has spilled what it had.
            if (block.isRemoved())
                continue;
            var before = seen.contents.get(i);
            var after = count((Container) block);
            seen.contents.set(i, after);
            var items = new java.util.LinkedHashSet<>(before.keySet());
            items.addAll(after.keySet());
            for (var item : items) {
                int less = of(before, item) - of(after, item);
                if (less == 0)
                    continue;
                int gain = gains.computeIfAbsent(item, x -> of(own, x) - of(seen.own, x) + thrown.getOrDefault(x, 0));
                int moved = less > 0 ? Math.min(less, gain) : Math.min(-less, -gain);
                if (moved <= 0)
                    continue;
                gains.put(item, less > 0 ? gain - moved : gain + moved);
                moves.add(new Move(block, (less > 0 ? before : after).get(item).copyWithCount(moved), less > 0));
            }
        }
        seen.own = own;
        for (var move : moves)
            Events.fire(move.taken ? "take_item" : "put_item", Player.of(player),
                    new Place(player.level(), move.block.getBlockPos()), new Stack(move.stack));
    }
}
