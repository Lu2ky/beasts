package dev.beasts.item;

import dev.beasts.Beasts;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.animatable.client.GeoRenderProvider;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** Armadura de Raigambre. El peto admite la membrana del Rey Hada: con ella se vuela. */
public final class Armadura extends ArmorItem implements GeoItem {
    static final DeferredRegister<ArmorMaterial> MATERIALES = DeferredRegister.create(Registries.ARMOR_MATERIAL, Beasts.MODID);
    static final DeferredHolder<ArmorMaterial, ArmorMaterial> RAIGAMBRE = MATERIALES.register("raigambre", () -> new ArmorMaterial(
            Map.of(Type.HELMET, 3, Type.CHESTPLATE, 8, Type.LEGGINGS, 6, Type.BOOTS, 3, Type.BODY, 11), 18, SoundEvents.ARMOR_EQUIP_NETHERITE,
            () -> Ingredient.of(Objetos.LINGOTE.get()), List.of(new ArmorMaterial.Layer(Beasts.id("raigambre"))), 3.5F, 0.1F));
    public final boolean alada;
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    Armadura(Holder<ArmorMaterial> material, Type tipo, boolean alada, Item.Properties p) {
        super(material, tipo, p.durability(tipo.getDurability(40)).rarity(net.minecraft.world.item.Rarity.EPIC).fireResistant());
        this.alada = alada;
    }

    /** Cuántas piezas de Raigambre lleva puestas. */
    public static int piezas(LivingEntity e) {
        int n = 0;
        for (ItemStack s : e.getArmorSlots()) if (s.getItem() instanceof Armadura) n++;
        return n;
    }

    public static boolean alas(LivingEntity e) {
        return e.getItemBySlot(EquipmentSlot.CHEST).getItem() instanceof Armadura a && a.alada;
    }

    // Con la membrana se vuela de verdad: doble salto para despegar, como en creativo.
    @Override
    public net.minecraft.world.item.component.ItemAttributeModifiers getDefaultAttributeModifiers(ItemStack s) {
        var m = super.getDefaultAttributeModifiers(s);
        return alada ? m.withModifierAdded(net.neoforged.neoforge.common.NeoForgeMod.CREATIVE_FLIGHT, new net.minecraft.world.entity.ai.attributes.AttributeModifier(Beasts.id("kings_wings"), 1,
                net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE), net.minecraft.world.entity.EquipmentSlotGroup.CHEST) : m;
    }

    /** Quién volaba en el tick anterior. */
    private static final java.util.Set<java.util.UUID> VUELAN = new java.util.HashSet<>();

    /** Despegue, estela, desgaste y golpe contra el suelo al aterrizar. */
    @Override
    public void inventoryTick(ItemStack s, net.minecraft.world.level.Level nivel, net.minecraft.world.entity.Entity e, int hueco, boolean elegido) {
        if (!alada || !(nivel instanceof ServerLevel n) || !(e instanceof ServerPlayer j) || j.getItemBySlot(EquipmentSlot.CHEST) != s) return;
        boolean vuela = j.getAbilities().flying && !j.isSpectator(), volaba = vuela ? !VUELAN.add(j.getUUID()) : VUELAN.remove(j.getUUID());
        if (vuela && !volaba) {
            sonar(j, 1.1F, 0.75F);
            n.sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD, j.getX(), j.getY() + 0.1, j.getZ(), 26, 0.7, 0.05, 0.7, 0.12);
            n.sendParticles(Beasts.DESTELLO.get(), j.getX(), j.getY() + 0.9, j.getZ(), 40, 1, 0.4, 1, 0.08);
        }
        if (vuela) {
            if (j.tickCount % 10 == 0) sonar(j, 0.35F, 1.25F);
            if (j.tickCount % 2 == 0) n.sendParticles(Beasts.DESTELLO.get(), j.getX(), j.getY() + 0.8, j.getZ(), 2, 0.8, 0.3, 0.8, 0.01);
            if (j.tickCount % 60 == 0) s.hurtAndBreak(1, j, EquipmentSlot.CHEST);
        } else if (volaba && j.onGround()) {
            var suelo = nivel.getBlockState(j.getOnPos());
            if (!suelo.isAir()) for (int i = 0; i < 28; i++) {
                double g = i * Math.PI / 14;
                n.sendParticles(new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, suelo), j.getX() + Math.cos(g) * 1.5, j.getY() + 0.1, j.getZ() + Math.sin(g) * 1.5, 3, 0.2, 0.05, 0.2, 0.1);
            }
            dev.beasts.mundo.Salon.sonar(n, j.position(), "creak", 0.6F, 0.7F);
        }
    }

    private static void sonar(ServerPlayer j, float volumen, float tono) {
        j.serverLevel().playSound(null, j.getX(), j.getY(), j.getZ(), SoundEvents.PHANTOM_FLAP, net.minecraft.sounds.SoundSource.PLAYERS, volumen, tono);
        if (volumen > 1) j.serverLevel().playSound(null, j.getX(), j.getY(), j.getZ(), net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.get(Beasts.id("entity.reborn_king.teleport")), net.minecraft.sounds.SoundSource.PLAYERS, 0.6F, 1.1F);
    }

    @Override
    public void appendHoverText(ItemStack s, Item.TooltipContext c, List<Component> l, TooltipFlag f) {
        if (alada) for (String k : new String[]{"vuela", "despega"}) l.add(Component.translatable("armadura.beasts." + k).withStyle(st -> st.withColor(0x92F2C4)));
        else if (getType() == Type.CHESTPLATE) l.add(Component.translatable("armadura.beasts.admite").withStyle(net.minecraft.ChatFormatting.GRAY));
        l.add(Component.translatable("armadura.beasts.salto", Component.keybind("key.beasts.blink"), Salto.ALCANCE).withStyle(st -> st.withColor(0xF0A0C8)));
    }

    @Override
    public void createGeoRenderer(Consumer<GeoRenderProvider> con) {
        con.accept(dev.beasts.client.ArmaduraRenderer.proveedor());
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar c) {
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
