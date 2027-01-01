package io.github.sonofvader12.consolecrafting;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Proves unit tests can use real Minecraft items, which the craft handler tests will need. */
class MinecraftBootstrapTest {
	@BeforeAll
	static void bootstrapMinecraft() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void itemsAndStacksWorkInTests() {
		ItemStack planks = new ItemStack(Items.OAK_PLANKS, 4);

		assertEquals("minecraft:oak_planks", BuiltInRegistries.ITEM.getKey(planks.getItem()).toString());
		assertEquals(64, planks.getMaxStackSize());
	}
}
