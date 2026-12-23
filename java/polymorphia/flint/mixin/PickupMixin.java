package polymorphia.flint.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import polymorphia.flint.Watch;

/** Tells of items that players pick up, also when only a part of them fits. */
@Mixin(ItemEntity.class)
abstract class PickupMixin {
    @Unique private ItemStack flint$before = ItemStack.EMPTY;

    @Inject(method = "playerTouch", at = @At("HEAD"))
    private void flint$touch(Player player, CallbackInfo info) {
        if (player instanceof ServerPlayer)
            flint$before = ((ItemEntity) (Object) this).getItem().copy();
    }

    @Inject(method = "playerTouch", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;onItemPickup(Lnet/minecraft/world/entity/item/ItemEntity;)V"))
    private void flint$pickedUp(Player player, CallbackInfo info) {
        var item = (ItemEntity) (Object) this;
        int count = flint$before.getCount() - (item.isRemoved() ? 0 : item.getItem().getCount());
        if (player instanceof ServerPlayer p && count > 0)
            Watch.pickedUp(p, flint$before.copyWithCount(count), item);
    }
}
