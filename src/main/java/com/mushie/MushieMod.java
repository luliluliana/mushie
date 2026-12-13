package com.mushie;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityType;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.item.SpawnEggItem;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.util.Identifier;

public class MushieMod implements ModInitializer {
	public static final String MOD_ID = "mushie";

	public static final RegistryKey<EntityType<?>> MUSHIE_KEY =
			RegistryKey.of(RegistryKeys.ENTITY_TYPE, Identifier.of(MOD_ID, "mushie"));

	// Sin spawns en biomas: solo aparece con su huevo.
	public static final EntityType<MushieEntity> MUSHIE = FabricEntityType.Builder
			.createMob(MushieEntity::new, SpawnGroup.CREATURE,
					b -> b.defaultAttributes(MushieEntity::createMushieAttributes))
			.dimensions(1.0f, 1.0f)
			.maxTrackingRange(8)
			.build(MUSHIE_KEY);

	public static Item MUSHIE_SPAWN_EGG;
	public static Item STEMCAP;

	@Override
	public void onInitialize() {
		Registry.register(Registries.ENTITY_TYPE, MUSHIE_KEY, MUSHIE);

		RegistryKey<Item> eggKey = RegistryKey.of(RegistryKeys.ITEM, Identifier.of(MOD_ID, "mushie_spawn_egg"));
		MUSHIE_SPAWN_EGG = Registry.register(Registries.ITEM, eggKey,
				new SpawnEggItem(new Item.Settings().registryKey(eggKey).spawnEgg(MUSHIE)));

		// Gorro: no se puede equipar el jugador, solo se le pone a un Mushie con click derecho.
		RegistryKey<Item> capKey = RegistryKey.of(RegistryKeys.ITEM, Identifier.of(MOD_ID, "stemcap"));
		STEMCAP = Registry.register(Registries.ITEM, capKey,
				new Item(new Item.Settings().registryKey(capKey).maxCount(1)));

		ItemGroupEvents.modifyEntriesEvent(ItemGroups.SPAWN_EGGS).register(entries -> {
			entries.add(MUSHIE_SPAWN_EGG);
			entries.add(STEMCAP);
		});
		ItemGroupEvents.modifyEntriesEvent(ItemGroups.TOOLS).register(entries -> entries.add(STEMCAP));
	}
}
