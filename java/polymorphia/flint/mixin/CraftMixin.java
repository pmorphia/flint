package polymorphia.flint.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import polymorphia.flint.Watch;

/** Tells of items that players craft, or take out of a furnace. */
@Mixin(ItemStack.class)
abstract class CraftMixin {
    @Inject(method = "onCraftedBy", at = @At("HEAD"))
    private void flint$crafted(Player player, int count, CallbackInfo info) {
        var stack = (ItemStack) (Object) this;
        if (player instanceof ServerPlayer p && !stack.isEmpty() && count > 0)
            Watch.crafted(p, stack.copyWithCount(count));
    }
}
