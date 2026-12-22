package polymorphia.flint.mixin;

import com.mojang.blaze3d.platform.Window;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import polymorphia.flint.Hidden;

/** Keeps the window of a hidden game from appearing. */
@Mixin(Window.class)
abstract class WindowMixin {
    @Inject(method = "show", at = @At("HEAD"), cancellable = true)
    private void flint$wait(CallbackInfo info) {
        if (Hidden.waiting())
            info.cancel();
    }
}
