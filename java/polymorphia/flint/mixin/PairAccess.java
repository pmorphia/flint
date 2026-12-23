package polymorphia.flint.mixin;

import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The two halves of a large chest. */
@Mixin(CompoundContainer.class)
public interface PairAccess {
    @Accessor("container1") Container flint$first();
    @Accessor("container2") Container flint$second();
}
