package io.github.sonofvader12.consolecrafting.gametest;

import com.mojang.serialization.Codec;
import net.fabricmc.api.ModInitializer;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

/** Stands in for another mod: a component of its own, and a backpack that always has that component. */
public class ModdedTestItems implements ModInitializer {
	static final DataComponentType<String> CONTENTS = DataComponentType.<String>builder().persistent(Codec.STRING).build();
	static final Item BACKPACK = new Item(new Item.Properties().component(CONTENTS, ""));

	@Override
	public void onInitialize() {
		Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, id("contents"), CONTENTS);
		Registry.register(BuiltInRegistries.ITEM, id("backpack"), BACKPACK);
	}

	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath("consolecrafting-gametest", path);
	}
}
