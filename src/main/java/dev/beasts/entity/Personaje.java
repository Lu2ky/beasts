package dev.beasts.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.HashMap;
import java.util.Map;

/** Quien cuenta la historia: no pelea ni muere. El gesto y los labios los lleva la escena de cada jugador. */
public abstract class Personaje extends Entity implements GeoEntity {
    public final String nombre;
    public String gesto;
    /** Cuánto abre la boca, de 0 a 1. */
    public float labio, labioAntes;
    /** Cuánto se la ve: 0 es que no está. Al teletransportarse se afila en una línea de luz. */
    public float ver = 1, verAntes = 1;
    /** Cómo se inclina al volar, en grados: hacia delante y de lado. */
    public float cae, caeAntes, ladea, ladeaAntes;
    /** Lo deprisa que va, de 0 a 1: las alas baten con más fuerza. */
    public float brio;
    /** Lo que tiembla (llanto, miedo, rabia), de 0 a 1. */
    public float tiembla;
    /** A dónde mira, en el mundo; null si a ningún sitio. */
    public net.minecraft.world.phys.Vec3 mira;
    private final Map<String, RawAnimation> gestos = new HashMap<>();
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    protected Personaje(EntityType<?> tipo, Level nivel, String nombre) {
        super(tipo, nivel);
        this.nombre = nombre;
        gesto = "idle";
        setNoGravity(true);
        noPhysics = true;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar registro) {
        registro.add(new AnimationController<>(this, "gesto", 5, e -> e.setAndContinue(gestos.computeIfAbsent(gesto, g -> RawAnimation.begin().thenLoop("animation." + nombre + "." + g)))));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder datos) {
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    public boolean hurt(DamageSource fuente, float dano) {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean isIgnoringBlockTriggers() {
        return true;
    }
}
