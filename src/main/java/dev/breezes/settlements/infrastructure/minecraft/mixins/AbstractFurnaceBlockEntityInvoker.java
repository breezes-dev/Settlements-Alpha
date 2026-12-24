package dev.breezes.settlements.infrastructure.minecraft.mixins;

import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(AbstractFurnaceBlockEntity.class)
public interface AbstractFurnaceBlockEntityInvoker {

    /**
     * Returns whether fuel is burning, whatever the block's lit state says.
     */
    @Invoker("isLit")
    boolean invokeIsLit();

}
