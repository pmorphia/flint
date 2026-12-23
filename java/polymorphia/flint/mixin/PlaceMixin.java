package polymorphia.flint.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import polymorphia.flint.Watch;

/** Tells of blocks that players place. */
@Mixin(BlockItem.class)
abstract class PlaceMixin {
    @Inject(method = "place", at = @At("RETURN"))
    private void flint$placed(BlockPlaceContext context, CallbackInfoReturnable<InteractionResult> info) {
        if (info.getReturnValue().consumesAction() && context.getPlayer() instanceof ServerPlayer player)
            Watch.placed(player, context.getClickedPos());
    }
}
