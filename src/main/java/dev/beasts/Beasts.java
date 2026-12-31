package dev.beasts;

import dev.beasts.entity.DragonEntity;
import dev.beasts.entity.FlechaDienteEntity;
import dev.beasts.entity.OgroEntity;
import dev.beasts.entity.Habitante;
import dev.beasts.entity.Proyectil;
import dev.beasts.entity.Flor;
import dev.beasts.entity.Raiz;
import dev.beasts.entity.ReyHada;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import dev.beasts.item.Objetos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(Beasts.MODID)
public class Beasts {
    public static final String MODID = "beasts";

    private static final DeferredRegister<EntityType<?>> ENTIDADES = DeferredRegister.create(Registries.ENTITY_TYPE, MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    private static final DeferredRegister<SoundEvent> SONIDOS = DeferredRegister.create(Registries.SOUND_EVENT, MODID);

    public static final DeferredHolder<EntityType<?>, EntityType<OgroEntity>> OGRO = ENTIDADES.register("ogre_king",
            () -> EntityType.Builder.of(OgroEntity::new, MobCategory.MONSTER).sized(2.8F, 5.6F).eyeHeight(5.2F).clientTrackingRange(10).build("ogre_king"));
    public static final DeferredHolder<EntityType<?>, EntityType<DragonEntity>> DRAGON = ENTIDADES.register("dragon",
            () -> EntityType.Builder.of(DragonEntity::new, MobCategory.MONSTER).sized(3.5F, 3.8F).eyeHeight(3.7F).fireImmune().clientTrackingRange(12).build("dragon"));

    public static final DeferredHolder<EntityType<?>, EntityType<FlechaDienteEntity>> FLECHA = ENTIDADES.register("ogre_tooth_arrow",
            () -> EntityType.Builder.<FlechaDienteEntity>of(FlechaDienteEntity::new, MobCategory.MISC).sized(0.5F, 0.5F).eyeHeight(0.13F).clientTrackingRange(4).updateInterval(20).build("ogre_tooth_arrow"));
    public static final DeferredHolder<EntityType<?>, EntityType<Proyectil>> PROYECTIL = ENTIDADES.register("projectile",
            () -> EntityType.Builder.<Proyectil>of(Proyectil::new, MobCategory.MISC).sized(0.8F, 0.8F).clientTrackingRange(8).updateInterval(10).build("projectile"));

    public static final DeferredHolder<EntityType<?>, EntityType<Habitante>> CAZADOR = ENTIDADES.register("ogre_hunter",
            () -> EntityType.Builder.<Habitante>of((t, n) -> new Habitante(t, n, Habitante.Oficio.CAZADOR), MobCategory.MONSTER).sized(1.5F, 3.2F).clientTrackingRange(8).build("ogre_hunter"));
    public static final DeferredHolder<EntityType<?>, EntityType<Habitante>> BRUJO = ENTIDADES.register("ogre_shaman",
            () -> EntityType.Builder.<Habitante>of((t, n) -> new Habitante(t, n, Habitante.Oficio.BRUJO), MobCategory.MONSTER).sized(1.5F, 3.2F).clientTrackingRange(8).build("ogre_shaman"));
    public static final DeferredHolder<EntityType<?>, EntityType<Habitante>> GUARDIA = ENTIDADES.register("ogre_royal_guard",
            () -> EntityType.Builder.<Habitante>of((t, n) -> new Habitante(t, n, Habitante.Oficio.GUARDIA), MobCategory.MONSTER).sized(1.9F, 4.0F).clientTrackingRange(8).build("ogre_royal_guard"));
    public static final DeferredHolder<EntityType<?>, EntityType<Habitante>> CRIA = ENTIDADES.register("ogre_child",
            () -> EntityType.Builder.<Habitante>of((t, n) -> new Habitante(t, n, Habitante.Oficio.CRIA), MobCategory.MONSTER).sized(0.8F, 1.6F).clientTrackingRange(8).build("ogre_child"));
    public static final DeferredHolder<EntityType<?>, EntityType<Habitante>> JABALI = ENTIDADES.register("war_boar",
            () -> EntityType.Builder.<Habitante>of((t, n) -> new Habitante(t, n, Habitante.Oficio.JABALI), MobCategory.MONSTER).sized(1.5F, 1.7F).clientTrackingRange(8).build("war_boar"));
    public static final DeferredHolder<EntityType<?>, EntityType<ReyHada>> REY_HADA = ENTIDADES.register("reborn_king",
            () -> EntityType.Builder.of(ReyHada::new, MobCategory.MONSTER).sized(1.2F, 3.2F).eyeHeight(2.7F).fireImmune().clientTrackingRange(12).build("reborn_king"));
    public static final DeferredHolder<EntityType<?>, EntityType<dev.beasts.entity.HadaArraigada>> HADA_ARRAIGADA = ENTIDADES.register("rooted_fairy",
            () -> EntityType.Builder.of(dev.beasts.entity.HadaArraigada::new, MobCategory.MONSTER).sized(1.0F, 2.6F).eyeHeight(1.9F).fireImmune().clientTrackingRange(6).updateInterval(3).build("rooted_fairy"));
    public static final DeferredHolder<EntityType<?>, EntityType<dev.beasts.entity.Bell>> BELL = ENTIDADES.register("bell",
            () -> EntityType.Builder.of(dev.beasts.entity.Bell::new, MobCategory.MISC).sized(0.4F, 1.0F).eyeHeight(0.84F).noSave().noSummon().fireImmune().build("bell"));
    public static final DeferredHolder<EntityType<?>, EntityType<dev.beasts.entity.Reina>> REINA = ENTIDADES.register("fairy_queen",
            () -> EntityType.Builder.of(dev.beasts.entity.Reina::new, MobCategory.MISC).sized(1.8F, 3.4F).eyeHeight(2.0F).fireImmune().clientTrackingRange(8).updateInterval(40).build("fairy_queen"));
    public static final DeferredHolder<EntityType<?>, EntityType<Flor>> FLOR = ENTIDADES.register("ring_flower",
            () -> EntityType.Builder.<Flor>of(Flor::new, MobCategory.MISC).sized(1.2F, 0.6F).clientTrackingRange(8).updateInterval(20).noSave().fireImmune().build("ring_flower"));
    public static final DeferredHolder<EntityType<?>, EntityType<Raiz>> RAIZ = ENTIDADES.register("root",
            () -> EntityType.Builder.<Raiz>of(Raiz::new, MobCategory.MISC).sized(0.9F, 2.2F).noSave().clientTrackingRange(6).build("root"));

    public static final DeferredHolder<EntityType<?>, EntityType<dev.beasts.entity.Escena>> ESCENA = ENTIDADES.register("scene",
            () -> EntityType.Builder.<dev.beasts.entity.Escena>of(dev.beasts.entity.Escena::new, MobCategory.MISC).sized(1.6F, 1.8F).noSave().fireImmune().clientTrackingRange(8).updateInterval(20).build("scene"));

    private static final DeferredRegister<ParticleType<?>> PARTICULAS = DeferredRegister.create(Registries.PARTICLE_TYPE, MODID);
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> PETALO = PARTICULAS.register("petal", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> DESTELLO = PARTICULAS.register("sparkle", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> ESPORA = PARTICULAS.register("spore", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> HOJILLA = PARTICULAS.register("small_leaf", () -> new SimpleParticleType(false));

    public static final DeferredItem<Item> HUEVO_CAZADOR = ITEMS.register("ogre_hunter_spawn_egg", () -> new DeferredSpawnEggItem(CAZADOR, 0x96764A, 0x405C30, new Item.Properties()));
    public static final DeferredItem<Item> HUEVO_BRUJO = ITEMS.register("ogre_shaman_spawn_egg", () -> new DeferredSpawnEggItem(BRUJO, 0x686E96, 0x5AFFC8, new Item.Properties()));
    public static final DeferredItem<Item> HUEVO_GUARDIA = ITEMS.register("ogre_royal_guard_spawn_egg", () -> new DeferredSpawnEggItem(GUARDIA, 0x60784A, 0x70707C, new Item.Properties()));
    public static final DeferredItem<Item> HUEVO_CRIA = ITEMS.register("ogre_child_spawn_egg", () -> new DeferredSpawnEggItem(CRIA, 0x80AA5C, 0xBEAA82, new Item.Properties()));
    public static final DeferredItem<Item> HUEVO_JABALI = ITEMS.register("war_boar_spawn_egg", () -> new DeferredSpawnEggItem(JABALI, 0x604234, 0xD0C6A6, new Item.Properties()));
    public static final DeferredItem<Item> HUEVO_REY_HADA = ITEMS.register("reborn_king_spawn_egg", () -> new DeferredSpawnEggItem(REY_HADA, 0x1E4A3E, 0xF0CCB0, new Item.Properties()));
    public static final DeferredItem<Item> HUEVO_ARRAIGADA = ITEMS.register("rooted_fairy_spawn_egg", () -> new DeferredSpawnEggItem(HADA_ARRAIGADA, 0x8E8C8A, 0xF0A0C8, new Item.Properties()));
    public static final DeferredItem<Item> HUEVO_OGRO = ITEMS.register("ogre_king_spawn_egg",
            () -> new DeferredSpawnEggItem(OGRO, 0x688048, 0xE8DEBC, new Item.Properties()));
    public static final DeferredItem<Item> HUEVO_DRAGON = ITEMS.register("dragon_spawn_egg",
            () -> new DeferredSpawnEggItem(DRAGON, 0x92221E, 0xD6A060, new Item.Properties()));

    static {
        for (String nombre : new String[]{
                "ogre_king.idle", "ogre_king.roar", "ogre_king.hurt", "ogre_king.death", "ogre_king.step", "ogre_king.punch", "ogre_king.stomp", "ogre_king.smash",
                "ogre_king.sweep", "ogre_king.charge", "ogre_king.clash", "dragon.idle", "dragon.roar", "dragon.hurt", "dragon.death", "dragon.flap",
                "dragon.step", "dragon.fire", "dragon.bite", "reborn_king.idle", "reborn_king.hurt", "reborn_king.death", "reborn_king.teleport",
                "reborn_king.reshape", "reborn_king.rebirth", "reborn_king.lance", "reborn_king.thorn", "reborn_king.beam", "reborn_king.mace", "reborn_king.wheel",
                "reborn_king.fall", "reborn_king.gather", "reborn_king.last_beam", "reborn_king.ring", "reborn_king.beams",
                "rooted_fairy.idle", "rooted_fairy.awaken", "rooted_fairy.hurt", "rooted_fairy.death", "rooted_fairy.lash", "rooted_fairy.roots", "rooted_fairy.scream", "rooted_fairy.hum"}) {
            String id = "entity." + nombre;
            SONIDOS.register(id, () -> SoundEvent.createVariableRangeEvent(id(id)));
        }
        for (String s : new String[]{"heartbeat", "heart", "bounce", "creak", "roots", "branch", "split", "bloom", "heal", "fuse", "burst", "memory", "dawn"}) {
            SONIDOS.register("hall." + s, () -> SoundEvent.createVariableRangeEvent(id("hall." + s)));
        }
        for (String s : new String[]{"dead", "alive", "creak", "hum"}) SONIDOS.register("forest." + s, () -> SoundEvent.createVariableRangeEvent(id("forest." + s)));
        for (String pieza : new String[]{"ogre_king", "ogre_king_fury", "cocoon", "reborn_king", "reborn_king_fury", "victory", "danger", "transition", "cutoff", "dead_fairy_forest", "fairy_forest"}) {
            SONIDOS.register("music." + pieza, () -> SoundEvent.createVariableRangeEvent(id("music." + pieza)));
        }
    }

    public static ResourceLocation id(String ruta) {
        return ResourceLocation.fromNamespaceAndPath(MODID, ruta);
    }

    public Beasts(IEventBus bus) {
        ENTIDADES.register(bus);
        ITEMS.register(bus);
        SONIDOS.register(bus);
        PARTICULAS.register(bus);
        dev.beasts.mundo.ArbolEstructura.registrar(bus);
        dev.beasts.mundo.Arboleda.registrar(bus);
        dev.beasts.mundo.Brota.registrar(bus);
        dev.beasts.mundo.Bosque.registrar(bus);
        Objetos.registrar(bus);
        bus.addListener(dev.beasts.red.Red::registrar);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(dev.beasts.mundo.Salon::tick);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(dev.beasts.mundo.Renacer::tick);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(dev.beasts.mundo.Cuento::tick);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(dev.beasts.mundo.Cronica::tick);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(dev.beasts.mundo.Fragua::tick);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent e) -> {
            if (e.getNewAboutToBeSetTarget() instanceof net.minecraft.server.level.ServerPlayer j && dev.beasts.mundo.Cuento.oye(j)) e.setCanceled(true);
        });
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent e) -> {
            if (e.getEntity() instanceof net.minecraft.server.level.ServerPlayer j && (dev.beasts.mundo.Salon.mirando(j) || dev.beasts.mundo.Cuento.oye(j)) && !e.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) e.setCanceled(true);
            if (e.getEntity() instanceof dev.beasts.entity.BestiaEntity b && b.congelado() && !e.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) e.setCanceled(true);
        });
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent e) -> {
            if (e.getEntity() instanceof net.minecraft.server.level.ServerPlayer j) dev.beasts.red.Red.soltar(j);
        });
        bus.addListener((EntityAttributeCreationEvent e) -> {
            e.put(OGRO.get(), OgroEntity.atributos().build());
            e.put(DRAGON.get(), DragonEntity.atributos().build());
            e.put(REY_HADA.get(), ReyHada.atributos().build());
            e.put(CAZADOR.get(), Habitante.Oficio.CAZADOR.atributos().build());
            e.put(BRUJO.get(), Habitante.Oficio.BRUJO.atributos().build());
            e.put(GUARDIA.get(), Habitante.Oficio.GUARDIA.atributos().build());
            e.put(CRIA.get(), Habitante.Oficio.CRIA.atributos().build());
            e.put(HADA_ARRAIGADA.get(), dev.beasts.entity.HadaArraigada.atributos().build());
            e.put(JABALI.get(), Habitante.Oficio.JABALI.atributos().build());
        });
        bus.addListener((BuildCreativeModeTabContentsEvent e) -> {
            if (e.getTabKey() == CreativeModeTabs.COMBAT) {
                e.accept(Objetos.ESPADA_COBRE.get());
                Objetos.AFILADAS.values().forEach(x -> e.accept(x.get()));
                e.accept(Objetos.FLECHA_DIENTE.get());
            }
            if (e.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) dev.beasts.item.Objetos.UTILES.values().forEach(x -> e.accept(x.get()));
            if (e.getTabKey() == CreativeModeTabs.INGREDIENTS) {
                e.accept(dev.beasts.item.Objetos.RAIGAMBRE_BRUTO.get());
                e.accept(dev.beasts.item.Objetos.LINGOTE.get());
                e.accept(dev.beasts.item.Objetos.MEMBRANA.get());
            }
            if (e.getTabKey() == CreativeModeTabs.COMBAT) for (var x : java.util.List.of(dev.beasts.item.Objetos.YELMO, dev.beasts.item.Objetos.PETO, dev.beasts.item.Objetos.PETO_ALADO, dev.beasts.item.Objetos.GREBAS, dev.beasts.item.Objetos.BOTAS)) e.accept(x.get());
            if (e.getTabKey() == CreativeModeTabs.BUILDING_BLOCKS || e.getTabKey() == CreativeModeTabs.NATURAL_BLOCKS) dev.beasts.mundo.Bosque.TODOS.forEach(x -> e.accept(x.get()));
            if (e.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
                e.accept(Objetos.CRONICA.get());
                e.accept(Objetos.MESA_AFILADO.get());
            }
            if (e.getTabKey() == CreativeModeTabs.INGREDIENTS) e.accept(Objetos.DIENTE_OGRO.get());
            if (e.getTabKey() == CreativeModeTabs.SPAWN_EGGS) {
                e.accept(HUEVO_OGRO.get());
                e.accept(HUEVO_DRAGON.get());
                e.accept(HUEVO_CAZADOR.get());
                e.accept(HUEVO_BRUJO.get());
                e.accept(HUEVO_GUARDIA.get());
                e.accept(HUEVO_CRIA.get());
                e.accept(HUEVO_JABALI.get());
                e.accept(HUEVO_REY_HADA.get());
                e.accept(HUEVO_ARRAIGADA.get());
            }
        });
    }
}
