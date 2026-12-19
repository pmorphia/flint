package polymorphia.flint;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** The messages between the game client and the server, used by keys and the HUD. */
final class Net {
    /** A key the player pressed, by its "mod:id". */
    record Key(String id) implements CustomPacketPayload {
        static final Type<Key> TYPE = new Type<>(Identifier.fromNamespaceAndPath("flint", "key"));
        static final StreamCodec<RegistryFriendlyByteBuf, Key> CODEC =
                StreamCodec.composite(ByteBufCodecs.STRING_UTF8, Key::id, Key::new);

        @Override
        public Type<Key> type() {
            return TYPE;
        }
    }

    /** A line of text on the player's screen; empty text removes it. */
    record Hud(String id, String text, int x, int y) implements CustomPacketPayload {
        static final Type<Hud> TYPE = new Type<>(Identifier.fromNamespaceAndPath("flint", "hud"));
        static final StreamCodec<RegistryFriendlyByteBuf, Hud> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Hud::id, ByteBufCodecs.STRING_UTF8, Hud::text,
                ByteBufCodecs.VAR_INT, Hud::x, ByteBufCodecs.VAR_INT, Hud::y, Hud::new);

        @Override
        public Type<Hud> type() {
            return TYPE;
        }
    }

    static void register() {
        PayloadTypeRegistry.serverboundPlay().register(Key.TYPE, Key.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(Hud.TYPE, Hud.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Key.TYPE, (key, context) -> {
            var handler = Flint.keys.get(key.id());
            if (handler != null)
                handler.call(Player.of(context.player()));
        });
    }
}
