package polymorphia.flint;

import net.minecraft.world.item.ItemStack;

/** Some number of one item, with its name, enchantments, and other data. */
public final class Stack {
    final ItemStack stack;

    Stack(ItemStack stack) {
        this.stack = stack;
    }

    @Override
    public String toString() {
        return stack.getCount() + " " + stack.getHoverName().getString();
    }
}
