package polymorphia.flint.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.item.trading.MerchantOffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import polymorphia.flint.Watch;

/** Tells of trades with villagers and wandering traders. */
@Mixin(AbstractVillager.class)
abstract class TradeMixin {
    @Inject(method = "notifyTrade", at = @At("TAIL"))
    private void flint$traded(MerchantOffer offer, CallbackInfo info) {
        var villager = (AbstractVillager) (Object) this;
        if (villager.getTradingPlayer() instanceof ServerPlayer player)
            Watch.traded(player, villager, offer.getResult().copy());
    }
}
