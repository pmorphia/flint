package polymorphia.flint.mixin;

import com.mojang.blaze3d.platform.FramerateLimitTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import polymorphia.flint.Hidden;

/** Nobody sees the pictures of a hidden game, so it makes few. */
@Mixin(FramerateLimitTracker.class)
abstract class FramerateMixin {
    @Inject(method = "getFramerateLimit", at = @At("HEAD"), cancellable = true)
    private void flint$rest(CallbackInfoReturnable<Integer> info) {
        if (Hidden.waiting())
            info.setReturnValue(Hidden.ready ? 5 : 30);
    }
}
