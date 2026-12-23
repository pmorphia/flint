package polymorphia.flint.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import polymorphia.flint.Watch;

/** Tells of items that players throw away. */
@Mixin(ServerPlayer.class)
abstract class DropMixin {
    @Inject(method = "drop(Lnet/minecraft/world/item/ItemStack;ZLnet/minecraft/util/Prediction;)Lnet/minecraft/world/entity/item/ItemEntity;",
            at = @At("RETURN"))
    private void flint$dropped(ItemStack stack, boolean named, Prediction prediction, CallbackInfoReturnable<ItemEntity> info) {
        if (info.getReturnValue() != null)
            Watch.dropped((ServerPlayer) (Object) this, info.getReturnValue());
    }
}
