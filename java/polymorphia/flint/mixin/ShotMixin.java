package polymorphia.flint.mixin;

import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import polymorphia.flint.Watch;

/** Tells of blocks that arrows, snowballs, and the like hit. */
@Mixin(Projectile.class)
abstract class ShotMixin {
    @Inject(method = "onHit", at = @At("HEAD"))
    private void flint$hit(HitResult hit, CallbackInfo info) {
        if (hit instanceof BlockHitResult block && hit.getType() == HitResult.Type.BLOCK)
            Watch.shot((Projectile) (Object) this, block);
    }
}
