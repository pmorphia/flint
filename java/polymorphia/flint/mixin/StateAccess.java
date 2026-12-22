package polymorphia.flint.mixin;

import net.minecraft.world.level.block.state.BlockBehaviour;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** What `flint.change_block` changes of each state of a block. */
@Mixin(BlockBehaviour.BlockStateBase.class)
public interface StateAccess {
    @Mutable @Accessor("destroySpeed") void flint$hardness(float value);
    @Mutable @Accessor("lightEmission") void flint$light(int value);
}
