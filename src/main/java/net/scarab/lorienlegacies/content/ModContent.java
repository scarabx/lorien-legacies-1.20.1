package net.scarab.lorienlegacies.content;

import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.scarab.lorienlegacies.LorienLegacies;

/** The blocks, items, entities and sounds the legacies need. Registered when this class loads (LorienLegacies.onInitialize). */
public final class ModContent {
    // What a grown fireball leaves of the ground it chars (piece 6, ability.Scorch); textures from tools/gen_fire.py.
    // Already burned, they do not catch fire again.
    public static final Block CHARRED_EARTH = block("charred_earth", new Block(BlockBehaviour.Properties.of()
            .mapColor(MapColor.COLOR_BLACK).strength(0.5F).sound(SoundType.ROOTED_DIRT)));
    public static final Block SCORCHED_STONE = block("scorched_stone", new Block(BlockBehaviour.Properties.of()
            .mapColor(MapColor.COLOR_BLACK).instrument(NoteBlockInstrument.BASEDRUM).requiresCorrectToolForDrops().strength(1.5F, 6.0F)));
    public static final Block CHARRED_LOG = block("charred_log", new RotatedPillarBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.COLOR_BLACK).instrument(NoteBlockInstrument.BASS).strength(2.0F).sound(SoundType.WOOD)));
    public static final Block CHARRED_PLANKS = block("charred_planks", new Block(BlockBehaviour.Properties.of()
            .mapColor(MapColor.COLOR_BLACK).instrument(NoteBlockInstrument.BASS).strength(2.0F, 3.0F).sound(SoundType.WOOD)));
    /** What a block burned away leaves (piece 14, ability.BlockFire): a thin layer of ash, layered like snow, that never melts. */
    public static final Block ASH = block("ash", new SnowLayerBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GRAY)
            .replaceable().forceSolidOff().strength(0.1F).sound(SoundType.SAND)
            .isViewBlocking((state, level, pos) -> state.getValue(SnowLayerBlock.LAYERS) >= 8).pushReaction(PushReaction.DESTROY)));

    public static final Item KINETIC_PROJECTILE = item("kinetic_projectile", new KineticProjectileItem(new Item.Properties().stacksTo(1)));

    public static final EntityType<KineticProjectile> THROWN_KINETIC_PROJECTILE = entity("thrown_kinetic_projectile",
            FabricEntityTypeBuilder.<KineticProjectile>create(MobCategory.MISC, KineticProjectile::new)
                    .dimensions(EntityDimensions.fixed(0.25F, 0.25F)).build());
    /** One of Glacen's icicles in flight (Cryokinesis, piece 22). */
    public static final EntityType<GlacenIcicle> GLACEN_ICICLE = entity("glacen_icicle",
            FabricEntityTypeBuilder.<GlacenIcicle>create(MobCategory.MISC, GlacenIcicle::new)
                    .dimensions(EntityDimensions.fixed(0.25F, 0.25F)).trackRangeChunks(10).trackedUpdateRate(10)
                    .forceTrackedVelocityUpdates(true).build());
    /** Lumen's fireball in flight (piece 5). */
    public static final EntityType<LumenFireball> LUMEN_FIREBALL = entity("lumen_fireball",
            FabricEntityTypeBuilder.<LumenFireball>create(MobCategory.MISC, LumenFireball::new)
                    .dimensions(EntityDimensions.fixed(0.4F, 0.4F)).trackRangeChunks(10).trackedUpdateRate(10)
                    .forceTrackedVelocityUpdates(true).build());

    /** The hum when something is chosen on the radial menu (assets/lorienlegacies/sounds.json). */
    public static final SoundEvent MENU_CHOOSE = sound("menu.choose");

    // Lumen's fireball, all made from scratch (tools/gen_sounds.py)
    /** Fire running from the wrist over the hand. */
    public static final SoundEvent LUMEN_IGNITE = sound("lumen.ignite");
    /** The flames drawing into a ball that lifts off the hand. */
    public static final SoundEvent LUMEN_POP = sound("lumen.pop");
    /** The ball hovering over the hand (a loop). */
    public static final SoundEvent LUMEN_HOVER = sound("lumen.hover");
    /** The throw. */
    public static final SoundEvent LUMEN_THROW = sound("lumen.throw");
    /** The ball's roar in flight (a loop). */
    public static final SoundEvent LUMEN_FLY = sound("lumen.fly");
    /** The ball bursting into flames. */
    public static final SoundEvent LUMEN_EXPLODE = sound("lumen.explode");
    /** A mob engulfed and burning. */
    public static final SoundEvent LUMEN_BURN = sound("lumen.burn");
    /** The ash bursting apart. */
    public static final SoundEvent LUMEN_CRUMBLE = sound("lumen.crumble");
    /** An iron golem melting. */
    public static final SoundEvent LUMEN_MELT = sound("lumen.melt");
    /** The molten iron hardening. */
    public static final SoundEvent LUMEN_COOL = sound("lumen.cool");
    /** A fireball going out in water, or burning itself out. */
    public static final SoundEvent LUMEN_FIZZLE = sound("lumen.fizzle");
    /** A block catching fire from a blast (piece 14). */
    public static final SoundEvent LUMEN_BLOCK_CATCH = sound("lumen.block_catch");
    /** Blocks burning (a loop, following the fire). */
    public static final SoundEvent LUMEN_BLOCK_BURN = sound("lumen.block_burn");
    /** A burned block, or a thing, crumbling into ash. */
    public static final SoundEvent LUMEN_BLOCK_CRUMBLE = sound("lumen.block_crumble");
    /** Cryokinesis (piece 22): the frost hand's cold air gathering over the hand, or drawing back off it. */
    public static final SoundEvent GLACEN_FROST = sound("glacen.frost");
    /** An icicle crystallising in the frost over the hand. */
    public static final SoundEvent GLACEN_FORM = sound("glacen.form");
    /** The icicles launched. */
    public static final SoundEvent GLACEN_LAUNCH = sound("glacen.launch");
    /** An icicle shattering on a block, or breaking up at the end of its range. */
    public static final SoundEvent GLACEN_ICICLE_BREAK = sound("glacen.icicle_break");
    /** An icicle piercing a mob. */
    public static final SoundEvent GLACEN_PIERCE = sound("glacen.pierce");
    /** Ice growing over a mob until it is encased. */
    public static final SoundEvent GLACEN_ENCASE = sound("glacen.encase");
    /** The ice cracking and falling away: it thaws. */
    public static final SoundEvent GLACEN_THAW = sound("glacen.thaw");
    /** The ice shattering, the mob inside with it (and the spikes, at the end of an impale). */
    public static final SoundEvent GLACEN_SHATTER = sound("glacen.shatter");
    /** Spikes of ice bursting up out of the ground. */
    public static final SoundEvent GLACEN_ERUPT = sound("glacen.erupt");
    /** A spike going through a body. */
    public static final SoundEvent GLACEN_IMPALE = sound("glacen.impale");
    /** Telekinesis (piece 23) holding something: a low, living hum, looped on the client (ClientTelekinesis). */
    public static final SoundEvent TELEKINESIS_HUM = sound("telekinesis.hum");
    /** The same note hummed harder, fuller, looped under the hum and louder the faster the held thing moves. */
    public static final SoundEvent TELEKINESIS_HUM_SWELL = sound("telekinesis.hum_swell");
    /** The hum swelling up as something is grabbed. */
    public static final SoundEvent TELEKINESIS_GRAB = sound("telekinesis.grab");
    /** The hum falling away as it is let go. */
    public static final SoundEvent TELEKINESIS_RELEASE = sound("telekinesis.release");
    /** Deflect's guard going up. */
    public static final SoundEvent TELEKINESIS_GUARD = sound("telekinesis.guard");
    /** Deflect stopping a hit. */
    public static final SoundEvent TELEKINESIS_DEFLECTED = sound("telekinesis.deflected");
    /** A held thing slamming into a block. */
    public static final SoundEvent TELEKINESIS_SLAM = sound("telekinesis.slam");

    private ModContent() {
    }

    public static void register() {
        // the fields above register themselves when the class loads
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.NATURAL_BLOCKS).register(entries -> {
            entries.accept(CHARRED_EARTH);
            entries.accept(SCORCHED_STONE);
            entries.accept(CHARRED_LOG);
            entries.accept(CHARRED_PLANKS);
            entries.accept(ASH);
        });
    }

    /** A block and the item that places it. */
    private static Block block(String name, Block block) {
        ResourceLocation id = new ResourceLocation(LorienLegacies.MOD_ID, name);
        Registry.register(BuiltInRegistries.BLOCK, id, block);
        Registry.register(BuiltInRegistries.ITEM, id, new BlockItem(block, new Item.Properties()));
        return block;
    }

    private static Item item(String name, Item item) {
        return Registry.register(BuiltInRegistries.ITEM, new ResourceLocation(LorienLegacies.MOD_ID, name), item);
    }

    private static SoundEvent sound(String name) {
        ResourceLocation id = new ResourceLocation(LorienLegacies.MOD_ID, name);
        return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
    }

    private static <T extends EntityType<?>> T entity(String name, T type) {
        return Registry.register(BuiltInRegistries.ENTITY_TYPE, new ResourceLocation(LorienLegacies.MOD_ID, name), type);
    }
}
