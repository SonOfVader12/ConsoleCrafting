package io.github.sonofvader12.consolecrafting.client.mixin;

import io.github.sonofvader12.consolecrafting.client.CraftingScreenSwap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Fabric API can react to a screen opening but not replace it before it opens. */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {
	@ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
	private Screen consolecrafting$replaceCraftingScreen(Screen screen) {
		return CraftingScreenSwap.replace(screen);
	}
}
