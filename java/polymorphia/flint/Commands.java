package polymorphia.flint;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.BooleanArgument;
import net.minecraft.commands.arguments.DoubleArgument;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.LongArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.arguments.blocks.BlockStateArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.commands.arguments.item.ItemArgument;
import net.minecraft.network.chat.Component;

/**
 * Commands written as one line: "give_coins <who:player> <amount:int> [reason:text]". Words are
 * subcommands, <...> arguments, and [...] arguments that may be left out (the function then gets
 * an empty string, 0, or false, and for a player the one who ran the command).
 */
final class Commands {
    private enum Kind {
        INT(long.class), NUMBER(double.class), BOOL(boolean.class), WORD(String.class), TEXT(String.class),
        PLAYER(Player.class), ENTITY(Entity.class), ITEM(Stack.class), BLOCK(String.class), PLACE(Place.class);

        final Class<?> type;

        Kind(Class<?> type) {
            this.type = type;
        }
    }

    private record Part(String name, Kind kind, boolean optional) {} // kind null: a plain word

    private record Entry(List<Part> parts, Handler handler, boolean sender, boolean op) {}

    private static final List<Entry> entries = new ArrayList<>();

    static void add(String usage, String function, boolean op) {
        List<Part> parts = new ArrayList<>();
        for (var word : usage.trim().replaceFirst("^/", "").split("\\s+")) {
            char open = word.charAt(0), close = word.charAt(word.length() - 1);
            if (open != '<' && open != '[') {
                if (!parts.isEmpty() && parts.get(parts.size() - 1).optional())
                    throw bad(usage, "'" + word + "' follows an optional argument");
                parts.add(new Part(word, null, false));
                continue;
            }
            if (close != (open == '<' ? '>' : ']') || parts.isEmpty())
                throw bad(usage, "'" + word + "' is not <name:type> or [name:type]");
            var inner = word.substring(1, word.length() - 1).split(":", 2);
            Kind kind;
            try {
                kind = inner.length == 1 ? Kind.WORD : Kind.valueOf(inner[1].toUpperCase());
            } catch (IllegalArgumentException e) {
                throw bad(usage, "unknown type '" + inner[1]
                        + "' (int, number, bool, word, text, player, entity, item, block, place)");
            }
            if (open == '<' && parts.get(parts.size() - 1).optional())
                throw bad(usage, "'" + word + "' follows an optional argument");
            if (parts.get(parts.size() - 1).kind() == Kind.TEXT)
                throw bad(usage, "a text argument takes the rest of the line, so it comes last");
            if (open == '[' && (kind == Kind.ENTITY || kind == Kind.ITEM || kind == Kind.PLACE))
                throw bad(usage, "an argument of type " + inner[1] + " cannot be left out; write <" + inner[0] + ":" + inner[1] + ">");
            parts.add(new Part(inner[0], kind, open == '['));
        }
        List<Class<?>> types = new ArrayList<>();
        for (var part : parts)
            if (part.kind() != null)
                types.add(part.kind().type);
        Handler handler;
        boolean sender = false;
        var with = new ArrayList<Class<?>>(List.of(Player.class));
        with.addAll(types);
        try { // the player who ran it comes first, unless the function leaves them out
            handler = Handler.find(function, with.toArray(Class<?>[]::new));
            sender = handler.parameters().length > 0;
            if (sender && !types.isEmpty() && types.get(0) == Player.class && handler.parameters().length == types.size()
                    && java.util.Arrays.equals(handler.parameters(), types.toArray()))
                sender = false;
        } catch (IllegalArgumentException e) {
            try {
                handler = Handler.find(function, types.toArray(Class<?>[]::new));
            } catch (IllegalArgumentException second) {
                throw e;
            }
        }
        entries.add(new Entry(parts, handler, sender, op));
        if (Flint.server != null)
            throw new IllegalStateException("commands are declared at the top level, before the server starts");
    }

    private static IllegalArgumentException bad(String usage, String problem) {
        return new IllegalArgumentException("command \"" + usage + "\": " + problem);
    }

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        for (var entry : entries) {
            // Built from the end: each part holds the next.
            ArgumentBuilder<CommandSourceStack, ?> next = null;
            for (int i = entry.parts().size() - 1; i >= 0; i--) {
                var part = entry.parts().get(i);
                ArgumentBuilder<CommandSourceStack, ?> node = part.kind() == null
                        ? net.minecraft.commands.Commands.literal(part.name())
                        : net.minecraft.commands.Commands.argument(part.name(), argument(part.kind()));
                boolean complete = i == entry.parts().size() - 1 || entry.parts().get(i + 1).optional();
                if (complete) {
                    int given = i + 1;
                    node.executes(c -> run(entry, given, c));
                }
                if (next != null)
                    node.then(next);
                next = node;
            }
            @SuppressWarnings("unchecked")
            var root = (com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack>) next;
            if (entry.op())
                root.requires(net.minecraft.commands.Commands.hasPermission(
                        new net.minecraft.server.permissions.PermissionCheck.Require(
                                net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)));
            dispatcher.register(root);
        }
    }

    private static ArgumentType<?> argument(Kind kind) {
        return switch (kind) {
            case INT -> LongArgument.longArg();
            case NUMBER -> DoubleArgument.doubleArg();
            case BOOL -> BooleanArgument.bool();
            case WORD -> StringArgument.string();
            case TEXT -> StringArgument.greedyString();
            case PLAYER -> EntityArgument.player();
            case ENTITY -> EntityArgument.entity();
            case ITEM -> ItemArgument.item();
            case BLOCK -> BlockStateArgument.block();
            case PLACE -> BlockPosArgument.blockPos();
        };
    }

    private static Object value(Part part, CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        var name = part.name();
        return switch (part.kind()) {
            case INT -> LongArgument.getLong(c, name);
            case NUMBER -> DoubleArgument.getDouble(c, name);
            case BOOL -> BooleanArgument.getBool(c, name);
            case WORD, TEXT -> StringArgument.getString(c, name);
            case PLAYER -> Player.of(EntityArgument.getPlayer(c, name));
            case ENTITY -> Entity.of(EntityArgument.getEntity(c, name));
            case ITEM -> new Stack(ItemArgument.getItem(c, name).createItemStack(1));
            case BLOCK -> Flint.name(BlockStateArgument.getBlock(c, name).getState());
            case PLACE -> new Place(c.getSource().getLevel(), BlockPosArgument.getBlockPos(c, name));
        };
    }

    private static int run(Entry entry, int given, CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        List<Object> arguments = new ArrayList<>();
        if (entry.sender())
            arguments.add(Player.of(c.getSource().getPlayerOrException()));
        for (int i = 0; i < entry.parts().size(); i++) {
            var part = entry.parts().get(i);
            if (part.kind() == null)
                continue;
            if (i < given)
                arguments.add(value(part, c));
            else
                arguments.add(part.kind().type == long.class ? (Object) 0L : part.kind().type == double.class ? (Object) 0.0
                        : part.kind().type == boolean.class ? (Object) false : part.kind().type == String.class ? ""
                        : Player.of(c.getSource().getPlayerOrException()));
        }
        // A string the function returns is the reply.
        if (entry.handler().call(arguments.toArray()) instanceof String reply && !reply.isEmpty()) {
            Component text = Text.of(reply);
            c.getSource().sendSuccess(() -> text, false);
        }
        return 1;
    }
}
