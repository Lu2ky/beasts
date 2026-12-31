package dev.beasts.entity;

import dev.beasts.Beasts;
import dev.beasts.item.Objetos;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.function.Supplier;

/** Todo lo que lanzan las bestias. Daña sin romper bloques; el objeto que lleva dice qué es. */
public class Proyectil extends ThrowableItemProjectile {
    public enum Tipo {
        ROCA(() -> Items.MOSSY_COBBLESTONE, 18, 3, 0.05), FUEGO(() -> Items.FIRE_CHARGE, 12, 3, 0.05),
        JABALINA(() -> Objetos.JABALINA.get(), 9, 0, 0.02), LANZA(() -> Objetos.LANZA.get(), 18, 1.6, 0),
        ESPINA(() -> Objetos.ESPINA.get(), 6, 0, 0), RUEDA(() -> Objetos.RUEDA.get(), 11, 0, 0);

        final Supplier<Item> objeto;
        final float dano;
        final double radio, gravedad;

        Tipo(Supplier<Item> objeto, float dano, double radio, double gravedad) {
            this.objeto = objeto;
            this.dano = dano;
            this.radio = radio;
            this.gravedad = gravedad;
        }
    }

    private static final int IDA = 18;

    public Proyectil(EntityType<? extends ThrowableItemProjectile> tipo, Level nivel) {
        super(tipo, nivel);
    }

    private static Proyectil crear(LivingEntity duenio, Tipo tipo, Vec3 desde) {
        Proyectil p = new Proyectil(Beasts.PROYECTIL.get(), duenio.level());
        p.setOwner(duenio);
        p.setItem(new ItemStack(tipo.objeto.get()));
        p.setPos(desde);
        return p;
    }

    /** Lanza desde un punto para caer sobre el destino en los ticks indicados. */
    public static void lanzar(LivingEntity duenio, boolean fuego, Vec3 desde, Vec3 hasta, int ticks) {
        Proyectil p = crear(duenio, fuego ? Tipo.FUEGO : Tipo.ROCA, desde);
        Vec3 d = hasta.subtract(desde).scale(1.0 / ticks);
        p.setDeltaMovement(d.x, d.y + p.getDefaultGravity() * ticks / 2, d.z);
        duenio.level().addFreshEntity(p);
    }

    /** Dispara en línea recta. */
    public static void disparar(LivingEntity duenio, Tipo tipo, Vec3 desde, Vec3 hasta, float velocidad) {
        Proyectil p = crear(duenio, tipo, desde);
        Vec3 d = hasta.subtract(desde);
        p.shoot(d.x, d.y + d.horizontalDistance() * tipo.gravedad * 2, d.z, velocidad, 0);
        duenio.level().addFreshEntity(p);
    }

    public Tipo tipo() {
        for (Tipo t : Tipo.values()) if (getItem().is(t.objeto.get())) return t;
        return Tipo.ROCA;
    }

    @Override
    protected Item getDefaultItem() {
        return Items.MOSSY_COBBLESTONE;
    }

    @Override
    protected double getDefaultGravity() {
        return tipo().gravedad;
    }

    @Override
    protected boolean canHitEntity(Entity e) {
        return tipo() != Tipo.RUEDA && !(e instanceof BestiaEntity) && !(e instanceof Proyectil) && super.canHitEntity(e);
    }

    @Override
    public void tick() {
        Tipo tipo = tipo();
        if (tipo == Tipo.RUEDA) {
            rodar();
            return;
        }
        super.tick();
        // Sin gravedad no debe frenarse con el aire.
        if (tipo.gravedad == 0 && !isInWater()) setDeltaMovement(getDeltaMovement().scale(1 / 0.99));
        if (level().isClientSide) {
            if (tipo == Tipo.FUEGO) level().addParticle(ParticleTypes.FLAME, getX(), getY() + 0.3, getZ(), 0, 0, 0);
            if (tipo == Tipo.LANZA) for (int i = 0; i < 4; i++) {
                double g = tickCount * 1.1 + i * Math.PI / 2;
                level().addParticle(i == 0 ? Beasts.PETALO.get() : Beasts.DESTELLO.get(), getX() + Math.cos(g) * 0.4, getY() + 0.3 + Math.sin(g) * 0.4, getZ() + Math.sin(g) * 0.4, 0, 0, 0);
            }
            if (tipo == Tipo.ESPINA) level().addParticle(Beasts.DESTELLO.get(), getX(), getY() + 0.3, getZ(), 0, 0, 0);
        }
        if (tickCount > 120) discard();
    }

    /** La rueda sale, frena y vuelve a su dueño; corta a la ida y a la vuelta. */
    private void rodar() {
        baseTick();
        Entity duenio = getOwner();
        Vec3 v = getDeltaMovement();
        if (!level().isClientSide) {
            if (tickCount > 80 || duenio == null || !duenio.isAlive() || tickCount > IDA + 8 && distanceTo(duenio) < 2.5) {
                discard();
                return;
            }
            if (tickCount > IDA) {
                Vec3 vuelta = duenio.position().add(0, 1, 0).subtract(position()).normalize().scale(1.1);
                v = v.lerp(vuelta, 0.14);
                setDeltaMovement(v);
                hasImpulse = true;
            }
            for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(0.5), x -> !(x instanceof BestiaEntity))) {
                if (e.hurt(damageSources().mobProjectile(this, (LivingEntity) duenio), tipo().dano)) {
                    e.push(v.x * 0.5, 0.3, v.z * 0.5);
                    e.hurtMarked = true;
                }
            }
        } else if (tickCount % 2 == 0) level().addParticle(Beasts.PETALO.get(), getX(), getY() + 0.4, getZ(), 0, 0.02, 0);
        setPos(position().add(v));
    }

    @Override
    protected void onHit(HitResult golpe) {
        super.onHit(golpe);
        if (!(level() instanceof ServerLevel nivel)) return;
        Tipo tipo = tipo();
        LivingEntity duenio = getOwner() instanceof LivingEntity l ? l : null;
        double alcance = tipo.radio > 0 ? tipo.radio : 0.5;
        for (LivingEntity e : nivel.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(alcance), x -> x.isAlive() && !(x instanceof BestiaEntity))) {
            // las espinas van en ráfaga: que no las absorba la invulnerabilidad de la anterior
            if (tipo == Tipo.ESPINA) e.invulnerableTime = 0;
            if (!e.hurt(damageSources().mobProjectile(this, duenio), tipo.dano)) continue;
            if (tipo == Tipo.FUEGO) e.igniteForSeconds(4);
            if (tipo.radio > 0) {
                Vec3 d = e.position().subtract(position()).multiply(1, 0, 1).normalize();
                e.push(d.x * 0.8, 0.45, d.z * 0.8);
                e.hurtMarked = true;
            }
        }
        switch (tipo) {
            case FUEGO -> {
                nivel.sendParticles(ParticleTypes.FLAME, getX(), getY(), getZ(), 80, 0.4, 0.3, 0.4, 0.15);
                nivel.sendParticles(ParticleTypes.EXPLOSION, getX(), getY(), getZ(), 1, 0, 0, 0, 0);
            }
            case ROCA -> nivel.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, getItem()), getX(), getY(), getZ(), 80, 0.8, 0.5, 0.8, 0.25);
            case LANZA -> {
                nivel.sendParticles(Beasts.PETALO.get(), getX(), getY(), getZ(), 50, 0.2, 0.2, 0.2, 0.3);
                nivel.sendParticles(Beasts.DESTELLO.get(), getX(), getY(), getZ(), 50, 0.2, 0.2, 0.2, 0.4);
            }
            default -> nivel.sendParticles(Beasts.DESTELLO.get(), getX(), getY(), getZ(), 6, 0.1, 0.1, 0.1, 0.08);
        }
        if (tipo.radio > 0) nivel.playSound(null, getX(), getY(), getZ(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 1.2F, tipo == Tipo.ROCA ? 0.7F : 1.4F);
        else nivel.playSound(null, getX(), getY(), getZ(), SoundEvents.ARROW_HIT, SoundSource.HOSTILE, 0.8F, 1.2F);
        discard();
    }
}
