package io.github.sonofvader12.consolecrafting.client.mixin;

import io.github.sonofvader12.consolecrafting.client.ClientTabs;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundUpdateRecipesPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Fabric API has no event for the client receiving recipes in 1.21.1. */
@Mixin(ClientPacketListener.class)
abstract class ClientPacketListenerMixin {
	@Inject(method = "handleUpdateRecipes", at = @At("TAIL"))
	private void consolecrafting$onRecipesReceived(ClientboundUpdateRecipesPacket packet, CallbackInfo info) {
		ClientTabs.onRecipesReceived();
	}
}
