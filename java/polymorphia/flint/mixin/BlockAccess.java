package polymorphia.flint.mixin;

import net.minecraft.world.level.block.state.BlockBehaviour;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** What `flint.change_block` changes of a block. */
@Mixin(BlockBehaviour.class)
public interface BlockAccess {
    @Mutable @Accessor("explosionResistance") void flint$resistance(float value);
    @Mutable @Accessor("friction") void flint$friction(float value);
    @Mutable @Accessor("speedFactor") void flint$speed(float value);
    @Mutable @Accessor("jumpFactor") void flint$jump(float value);
}
