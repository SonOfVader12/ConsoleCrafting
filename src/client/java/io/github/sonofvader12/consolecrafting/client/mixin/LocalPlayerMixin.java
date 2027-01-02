package io.github.sonofvader12.consolecrafting.client.mixin;

import io.github.sonofvader12.consolecrafting.client.CraftingScreenSwap;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Runs when the server closes the open container, and after the player has told the server about closing it. */
@Mixin(LocalPlayer.class)
abstract class LocalPlayerMixin {
	@Inject(method = "clientSideCloseContainer", at = @At("HEAD"))
	private void consolecrafting$onContainerClosed(CallbackInfo info) {
		CraftingScreenSwap.onContainerClosed();
	}
}
