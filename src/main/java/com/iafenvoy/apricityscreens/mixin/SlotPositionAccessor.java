package com.iafenvoy.apricityscreens.mixin;

import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Only used on the active client menu. Slot identity and network indices never change.
 */
@Mixin(Slot.class)
public interface SlotPositionAccessor {
    @Mutable
    @Accessor("x")
    void apricityScreens$setX(int x);

    @Mutable
    @Accessor("y")
    void apricityScreens$setY(int y);
}
