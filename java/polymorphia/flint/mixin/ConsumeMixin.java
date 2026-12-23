package polymorphia.flint.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import polymorphia.flint.Watch;

/** Tells of what players eat and drink. */
@Mixin(Consumable.class)
abstract class ConsumeMixin {
    @Inject(method = "onConsume", at = @At("HEAD"))
    private void flint$consumed(Level level, LivingEntity who, ItemStack stack, CallbackInfoReturnable<ItemStack> info) {
        if (who instanceof ServerPlayer player)
            Watch.consumed(player, stack.copyWithCount(1));
    }
}
