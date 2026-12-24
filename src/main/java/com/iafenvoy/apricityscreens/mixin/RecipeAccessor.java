package com.iafenvoy.apricityscreens.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AbstractRecipeBookScreen.class)
public interface RecipeAccessor {
    @org.spongepowered.asm.mixin.gen.Invoker("getRecipeBookButtonPosition")
    net.minecraft.client.gui.navigation.ScreenPosition apricityScreens$buttonPosition();
    @Accessor("recipeBookComponent") RecipeBookComponent<?> apricityScreens$book();
}
