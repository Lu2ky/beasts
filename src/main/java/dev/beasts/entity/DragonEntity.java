package dev.beasts.entity;

import dev.beasts.item.Objetos;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.BowItem;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.PlayState;

public class DragonEntity extends BestiaEntity {
    public static final Ataque MORDISCO = new Ataque("bite", 20, 9);
    public static final Ataque FUEGO = new Ataque("fire", 72, 24);
    public static final Ataque DESPEGAR = new Ataque("takeoff", 24, 12);
    public static final Ataque ATERRIZAR = new Ataque("land", 24, 16);
    public static final Ataque COLETAZO = new Ataque("tail", 32, 18);
    public static final Ataque ALETAZO = new Ataque("gust", 40, 15);
    public static final Ataque METEOROS = new Ataque("meteors", 64, 22);
    private static final Ataque RUGIDO = new Ataque("roar", 64, 20);
    private static final EntityDataAccessor<Boolean> VOLANDO = SynchedEntityData.defineId(DragonEntity.class, EntityDataSerializers.BOOLEAN);

    private int esperaFuego;
    private int tiempoVuelo;
    private int esperaAletazo;
    private int esperaMeteoros = 100;

    public DragonEntity(EntityType<? extends Monster> tipo, Level nivel) {
        super(tipo, nivel, "dragon");
    }

    public static AttributeSupplier.Builder atributos() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 400)
                .add(Attributes.ARMOR, 10)
                .add(Attributes.MOVEMENT_SPEED, 0.28)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1)
                .add(Attributes.FOLLOW_RANGE, 56)
                .add(Attributes.STEP_HEIGHT, 1.5);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder datos) {
        super.defineSynchedData(datos);
        datos.define(VOLANDO, false);
    }

    public boolean volando() {
        return entityData.get(VOLANDO);
    }

    private void volar(boolean v) {
        entityData.set(VOLANDO, v);
        setNoGravity(v);
        tiempoVuelo = 0;
    }

    @Override
    public double alcance() {
        return 7;
    }

    @Override
    public Ataque elegirAtaque(LivingEntity o, double distancia) {
        if (volando() || espera > 0) return null;
        if (esperaMeteoros == 0 && distancia < 32) return METEOROS;
        if (distancia > 18 || o.getY() - getY() > 4) return DESPEGAR;
        // De espaldas o pegado al costado: coletazo.
        Vec3 frente = Vec3.directionFromRotation(0, yBodyRot);
        boolean detras = o.position().subtract(position()).multiply(1, 0, 1).normalize().dot(frente) < 0.2;
        if (distancia < 10 && (detras || random.nextInt(4) == 0)) return COLETAZO;
        if (distancia < 9 && esperaAletazo == 0) return ALETAZO;
        if (distancia < 15 && esperaFuego == 0) return FUEGO;
        return distancia <= alcance() ? MORDISCO : null;
    }

    @Override
    protected void customServerAiStep() {
        if (esperaFuego > 0) esperaFuego--;
        if (esperaAletazo > 0) esperaAletazo--;
        if (esperaMeteoros > 0 && getTarget() != null) esperaMeteoros--;
        super.customServerAiStep();
        if (!volando()) return;
        tiempoVuelo++;
        LivingEntity o = getTarget();
        if (o == null) {
            setDeltaMovement(0, -0.15, 0);
            if (onGround()) volar(false);
            return;
        }
        double distancia = Math.hypot(o.getX() - getX(), o.getZ() - getZ());
        boolean bajar = distancia < 9 || tiempoVuelo > 200;
        Vec3 meta = o.position().add(0, bajar ? 0 : 7, 0);
        Vec3 paso = meta.subtract(position()).normalize().scale(0.45);
        setDeltaMovement(paso.x, bajar ? -0.25 : paso.y, paso.z);
        mirar(o);
        // Desde el aire escupe bolas de fuego.
        if (!bajar && tiempoVuelo % (furia() ? 14 : 24) == 0) {
            Proyectil.lanzar(this, true, delante(4).add(0, 2, 0), o.position().add(0, 0.5, 0), (int) Math.max(12, distanceTo(o) / 1.2));
        }
        if (bajar && onGround() && ataque == null) {
            volar(false);
            empezar(ATERRIZAR);
            espera = 30;
        }
    }

    @Override
    protected void impacto(Ataque a, int t) {
        if (a == MORDISCO && t == a.impacto()) golpear(delante(5), 3.5, 60, 26, 1.2, 0.4);
        if (a == DESPEGAR && t == a.impacto()) {
            volar(true);
            setDeltaMovement(0, 0.6, 0);
        }
        if (a == COLETAZO && t == a.impacto()) golpear(position(), 10, 180, 20, 2.4, 0.6);
        if (a == ALETAZO) {
            esperaAletazo = 180;
            // dos batidas que lanzan lejos
            if (t == a.impacto() || t == a.impacto() + 13) golpear(position(), 15, 75, 8, 2.8, 0.7);
        }
        if (a == METEOROS) {
            esperaMeteoros = furia() ? 220 : 400;
            if (t >= a.impacto() && t <= 52 && t % (furia() ? 3 : 5) == 0) meteoro();
        }
        if (a == FUEGO) {
            esperaFuego = furia() ? 70 : 120;
            if (t >= a.impacto() && t <= 52) llamarada(t);
        }
    }

    private void meteoro() {
        if (!(level() instanceof ServerLevel nivel)) return;
        for (var jugador : nivel.players()) {
            if (jugador.isSpectator() || jugador.isCreative() && jugador != getTarget() || distanceTo(jugador) > 48) continue;
            Vec3 cae = jugador.position().add(random.nextGaussian() * 3, 0, random.nextGaussian() * 3);
            // el anillo avisa de dónde va a caer
            for (int i = 0; i < 16; i++) {
                double a = i * Math.PI / 8;
                nivel.sendParticles(ParticleTypes.SMALL_FLAME, cae.x + Math.cos(a) * 2, cae.y + 0.1, cae.z + Math.sin(a) * 2, 2, 0, 0, 0, 0);
            }
            Proyectil.lanzar(this, true, cae.add(0, 16, 0), cae, 24);
        }
    }

    private void llamarada(int t) {
        if (!(level() instanceof ServerLevel nivel)) return;
        Vec3 frente = Vec3.directionFromRotation(0, yBodyRot);
        Vec3 boca = position().add(frente.scale(5.5)).add(0, 2.1, 0);
        LivingEntity o = getTarget();
        Vec3 dir = o != null ? o.position().add(0, 1, 0).subtract(boca).normalize() : frente;
        for (int i = 0; i < 12; i++) {
            Vec3 v = dir.add(random.nextGaussian() * 0.12, random.nextGaussian() * 0.08, random.nextGaussian() * 0.12);
            nivel.sendParticles(ParticleTypes.FLAME, boca.x, boca.y, boca.z, 0, v.x, v.y, v.z, 0.7);
        }
        if (t % 5 != 0) return;
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(16), x -> x != this && x.isAlive())) {
            Vec3 d = e.getBoundingBox().getCenter().subtract(boca);
            if (d.length() < 15 && d.normalize().dot(dir) > 0.83 && e.hurt(damageSources().mobAttack(this), furia() ? 12 : 9)) e.igniteForSeconds(8);
        }
    }

    private static boolean conEspada(DamageSource fuente) {
        ItemStack arma = fuente.getWeaponItem();
        return fuente.getDirectEntity() instanceof LivingEntity && arma != null && Objetos.esAfilada(arma);
    }

    // Una espada afilada hace la mitad de daño.
    @Override
    public boolean hurt(DamageSource fuente, float cantidad) {
        return super.hurt(fuente, conEspada(fuente) ? cantidad * 0.5F : cantidad);
    }

    // Flecha de diente de ogro disparada con arco, o espada afilada.
    @Override
    protected boolean puedeHerir(DamageSource fuente) {
        if (conEspada(fuente)) return true;
        return fuente.getDirectEntity() instanceof AbstractArrow flecha
                && flecha.getPickupItemStackOrigin().is(Objetos.FLECHA_DIENTE.get())
                && flecha.getWeaponItem() != null && flecha.getWeaponItem().getItem() instanceof BowItem;
    }

    @Override
    protected Ataque rugido() {
        return RUGIDO;
    }

    @Override
    protected int ticksMuerte() {
        return 100;
    }

    @Override
    public void die(DamageSource fuente) {
        if (!level().isClientSide) volar(false);
        super.die(fuente);
    }

    @Override
    public boolean causeFallDamage(float altura, float multiplicador, DamageSource fuente) {
        return false;
    }

    @Override
    protected PlayState movimiento(AnimationState<BestiaEntity> estado) {
        if (volando()) return bucle(estado, "fly");
        if (estado.isMoving()) return bucle(estado, "walk");
        return bucle(estado, "idle");
    }

    @Override
    protected String[] acciones() {
        return new String[]{"bite", "fire", "takeoff", "land", "tail", "gust", "meteors", "roar", "hurt"};
    }
}
