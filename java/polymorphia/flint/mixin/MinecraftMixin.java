package polymorphia.flint.mixin;

import com.mojang.renderpearl.api.device.GpuSurface;
import com.mojang.renderpearl.api.device.SurfaceException;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import polymorphia.flint.Hidden;

/** A hidden game draws nothing to its window: on Wayland, that would wait until the window is shown. */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {
    @Redirect(method = "renderFrame", at = @At(value = "INVOKE",
            target = "Lcom/mojang/renderpearl/api/device/GpuSurface;acquireNextTexture()V"))
    private void flint$skip(GpuSurface surface) throws SurfaceException {
        if (!Hidden.waiting())
            surface.acquireNextTexture();
    }
}
