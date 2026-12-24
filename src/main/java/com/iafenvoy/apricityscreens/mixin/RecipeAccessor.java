package com.iafenvoy.apricityscreens.mixin;

import net.minecraft.client.gui.navigation.ScreenPosition;
import net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(AbstractRecipeBookScreen.class)
public interface RecipeAccessor {
    @Invoker("getRecipeBookButtonPosition")
    ScreenPosition apricityScreens$buttonPosition();

    @Accessor("recipeBookComponent")
    RecipeBookComponent<?> apricityScreens$book();
}
