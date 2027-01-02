package io.github.sonofvader12.consolecrafting.client.mixin;

import io.github.sonofvader12.consolecrafting.client.CraftingKey;
import net.minecraft.client.KeyboardHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Key mappings count the repeats of a held key as presses, and cannot tell them apart. */
@Mixin(KeyboardHandler.class)
abstract class KeyboardHandlerMixin {
	@Inject(method = "keyPress", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
			target = "Lnet/minecraft/client/KeyMapping;click(Lcom/mojang/blaze3d/platform/InputConstants$Key;)V"))
	private void consolecrafting$afterClick(long window, int key, int scanCode, int action, int modifiers, CallbackInfo info) {
		CraftingKey.afterClick(key, scanCode, action);
	}
}
