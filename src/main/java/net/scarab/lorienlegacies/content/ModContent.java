package net.scarab.lorienlegacies.content;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.scarab.lorienlegacies.LorienLegacies;

/** The items, entities and sounds the legacies need. Registered when this class loads (LorienLegacies.onInitialize). */
public final class ModContent {
    /** Only the flying iceball shows it; not obtainable. */
    public static final Item ICEBALL = item("iceball", new Item(new Item.Properties()));
    public static final Item KINETIC_PROJECTILE = item("kinetic_projectile", new KineticProjectileItem(new Item.Properties().stacksTo(1)));

    public static final EntityType<IceballProjectile> ICEBALL_PROJECTILE = entity("iceball_projectile",
            FabricEntityTypeBuilder.<IceballProjectile>create(MobCategory.MISC, IceballProjectile::new)
                    .dimensions(EntityDimensions.fixed(0.25F, 0.25F)).build());
    public static final EntityType<KineticProjectile> THROWN_KINETIC_PROJECTILE = entity("thrown_kinetic_projectile",
            FabricEntityTypeBuilder.<KineticProjectile>create(MobCategory.MISC, KineticProjectile::new)
                    .dimensions(EntityDimensions.fixed(0.25F, 0.25F)).build());
    public static final EntityType<Icicles> ICICLES = entity("icicles",
            FabricEntityTypeBuilder.<Icicles>create(MobCategory.MISC, Icicles::new)
                    .dimensions(EntityDimensions.fixed(0.5F, 0.8F)).build());

    /** The hum when something is chosen on the radial menu (assets/lorienlegacies/sounds.json). */
    public static final SoundEvent MENU_CHOOSE = Registry.register(BuiltInRegistries.SOUND_EVENT,
            new ResourceLocation(LorienLegacies.MOD_ID, "menu.choose"),
            SoundEvent.createVariableRangeEvent(new ResourceLocation(LorienLegacies.MOD_ID, "menu.choose")));

    private ModContent() {
    }

    public static void register() {
        // the fields above register themselves when the class loads
    }

    private static Item item(String name, Item item) {
        return Registry.register(BuiltInRegistries.ITEM, new ResourceLocation(LorienLegacies.MOD_ID, name), item);
    }

    private static <T extends EntityType<?>> T entity(String name, T type) {
        return Registry.register(BuiltInRegistries.ENTITY_TYPE, new ResourceLocation(LorienLegacies.MOD_ID, name), type);
    }
}
