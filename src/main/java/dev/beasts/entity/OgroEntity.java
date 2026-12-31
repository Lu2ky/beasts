package dev.beasts.entity;

import dev.beasts.Beasts;
import dev.beasts.item.Objetos;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.PlayState;

public class OgroEntity extends BestiaEntity {
    public static final Ataque GOLPE = new Ataque("attack", 28, 16);
    public static final Ataque APLASTAR = new Ataque("smash", 36, 20);
    public static final Ataque PISOTON = new Ataque("stomp", 32, 18);
    public static final Ataque BARRIDO = new Ataque("sweep", 32, 17);
    public static final Ataque EMBESTIDA = new Ataque("charge", 50, 8);
    public static final Ataque LANZAR = new Ataque("throw", 32, 20);
    public static final Ataque SALTO = new Ataque("leap", 40, 10);
    public static final Ataque RAICES = new Ataque("roots", 36, 20);
    public static final Ataque ESPORAS = new Ataque("spores", 48, 20);
    public static final Ataque LLAMADA = new Ataque("summon", 32, 18);
    private static final int CAPULLO = 100;
    /** Guardias vivos a la vez, como mucho, alrededor del rey. */
    private static final int GUARDIAS = 2;
    private static final EntityDataAccessor<Integer> TRANSFORMANDO = SynchedEntityData.defineId(OgroEntity.class, EntityDataSerializers.INT);
    private static final Ataque RUGIDO = new Ataque("roar", 48, 24);
    private static final Ataque LEVANTA = new Ataque("rise", 44, 0);
    private static final EntityDataAccessor<Boolean> SENTADO = SynchedEntityData.defineId(OgroEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> EMBISTIENDO = SynchedEntityData.defineId(OgroEntity.class, EntityDataSerializers.BOOLEAN);

    private Vec3 rumbo = Vec3.ZERO;
    private int ocioso;
    private int esperaEmbestida;
    private int esperaRoca;
    private int esperaSalto;
    private int esperaRaices = 60;
    private int esperaEsporas = 160;
    private int esperaLlamada = 260;

    public OgroEntity(EntityType<? extends Monster> tipo, Level nivel) {
        super(tipo, nivel, "ogre_king");
    }

    public static AttributeSupplier.Builder atributos() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 450)
                .add(Attributes.ARMOR, 10)
                .add(Attributes.MOVEMENT_SPEED, 0.29)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.9)
                .add(Attributes.FOLLOW_RANGE, 48)
                .add(Attributes.STEP_HEIGHT, 1.5);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder datos) {
        super.defineSynchedData(datos);
        datos.define(EMBISTIENDO, false);
        datos.define(SENTADO, false);
        datos.define(TRANSFORMANDO, 0);
    }

    @Override
    public void empezar(Ataque a) {
        if (a == EMBESTIDA) {
            // La embestida es un bucle del controlador de movimiento, no una acción suelta.
            ataque = a;
            tickAtaque = 0;
            getNavigation().stop();
            entityData.set(EMBISTIENDO, true);
            esperaEmbestida = furia() ? 80 : 140;
        } else {
            super.empezar(a);
        }
    }

    @Override
    public boolean aturdir(int ticks) {
        if (transformando() > 0 || sentado() || !super.aturdir(ticks)) return false;
        entityData.set(EMBISTIENDO, false);
        return true;
    }

    @Override
    public double alcance() {
        return 5;
    }

    @Override
    public Ataque elegirAtaque(LivingEntity o, double distancia) {
        if (espera > 0) return null;
        // La magia del árbol va por delante de los golpes.
        if (esperaLlamada == 0) return LLAMADA;
        if (esperaRaices == 0 && distancia < 22) return RAICES;
        if (esperaEsporas == 0 && distancia < 12) return ESPORAS;
        if (distancia > 8 && distancia < 24 && esperaEmbestida == 0 && onGround()) return EMBESTIDA;
        if (distancia > 6 && distancia < 18 && esperaSalto == 0 && onGround()) return SALTO;
        // La roca también castiga a quien se sube a algo para no ser alcanzado.
        if ((distancia > 7 || o.getY() - getY() > 4) && distancia < 40 && esperaRoca == 0) return LANZAR;
        if (distancia > alcance() || o.getY() - getY() > 6) return null;
        Ataque[] opciones = {GOLPE, APLASTAR, PISOTON, BARRIDO};
        return opciones[random.nextInt(opciones.length)];
    }

    @Override
    protected void customServerAiStep() {
        dev.beasts.mundo.Salon.vive(this);
        if (esperaEmbestida > 0) esperaEmbestida--;
        if (esperaRoca > 0) esperaRoca--;
        if (esperaSalto > 0) esperaSalto--;
        if (getTarget() != null) {
            if (esperaRaices > 0) esperaRaices--;
            if (esperaEsporas > 0) esperaEsporas--;
            if (esperaLlamada > 0) esperaLlamada--;
        }
        if (transformando() > 0) {
            transformar();
            return;
        }
        if (sigueAturdido()) return;
        // antes de pensar en nada: recién aparecido se sienta sin llegar a fijarse en nadie
        volverAlTrono();
        if (sentado()) {
            esperar();
            return;
        }
        super.customServerAiStep();
        if (ataque != EMBESTIDA && entityData.get(EMBISTIENDO)) entityData.set(EMBISTIENDO, false);
    }

    // ---------- el trono ----------

    /** Espera en su trono hasta que ve entrar a alguien. */
    public boolean sentado() {
        return entityData.get(SENTADO);
    }

    private boolean hayTrono() {
        for (double k : new double[]{19, 18.2, 19.6}) if (esAsiento(enTrono(k, 0, 2))) return true;
        return false;
    }

    private boolean arenaVacia() {
        Vec3 c = casa().getBottomCenter();
        for (var p : level().players()) {
            Vec3 d = p.position().subtract(c);
            if (!p.isSpectator() && !p.isCreative() && p.isAlive() && d.horizontalDistance() <= RADIO && Math.abs(d.y) < 20) return false;
        }
        return true;
    }

    // Recién aparecido ya está sentado; si se queda solo tras una pelea, vuelve andando.
    private void volverAlTrono() {
        if (sentado() || ataque != null || !onGround() && tickCount > 40 || !arenaVacia() || !hayTrono()) {
            ocioso = 0;
            return;
        }
        // la entidad queda de pie delante del asiento; la animación echa el cuerpo hacia atrás
        Vec3 p = enTrono(15.9, 0, 0);
        ocioso++;
        if (tickCount > 40 && ocioso < 60) return;
        if (tickCount > 40 && ocioso < 400 && position().distanceTo(p) > 1.6) {
            if (ocioso % 10 == 0) getNavigation().moveTo(p.x, p.y, p.z, 0.9);
            return;
        }
        getNavigation().stop();
        setTarget(null);
        teleportTo(p.x, p.y, p.z);
        entityData.set(SENTADO, true);
        ocioso = 0;
    }

    private void esperar() {
        getNavigation().stop();
        setDeltaMovement(0, Math.min(0, getDeltaMovement().y), 0);
        Vec3 d = casa().getBottomCenter().subtract(position());
        float yaw = (float) (Math.toDegrees(Math.atan2(d.z, d.x)) - 90);
        setYRot(yaw);
        yBodyRot = yaw;
        yHeadRot = yaw;
        if (tickCount % 10 == 0 && getHealth() < getMaxHealth()) heal(getMaxHealth() * 0.01F);
        marcador(getHealth() / getMaxHealth());
        if (tickCount % 5 != 0) return;
        for (var p : level().players()) {
            Vec3 c = p.position().subtract(casa().getBottomCenter());
            if (p.isSpectator() || p.isCreative() || !p.isAlive() || c.horizontalDistance() > RADIO - 2 || Math.abs(c.y) > 12 || !hasLineOfSight(p)) continue;
            levantar(p);
            return;
        }
    }

    private void levantar(LivingEntity o) {
        entityData.set(SENTADO, false);
        setTarget(o);
        empezar(LEVANTA);
        rugidoPendiente = true;
    }

    @Override
    protected void impacto(Ataque a, int t) {
        LivingEntity o = getTarget();
        if (a == RAICES) {
            esperaRaices = furia() ? 90 : 150;
            if (t == a.impacto() && o != null) {
                // tres surcos de raíces que corren hacia el jugador
                Vec3 d = o.position().subtract(position()).multiply(1, 0, 1).normalize();
                for (int s = -1; s <= 1; s++) {
                    Vec3 rumbo = d.yRot(s * 0.32F);
                    for (int i = 1; i <= 9; i++) Raiz.brotar(this, position().add(rumbo.scale(1.5 + i * 2)).add(0, 1, 0), 4 + i * 2, 13);
                }
            }
            return;
        }
        if (a == ESPORAS) {
            esperaEsporas = furia() ? 180 : 280;
            if (t >= a.impacto() && t <= 44) esporas(t);
            return;
        }
        if (a == LLAMADA) {
            esperaLlamada = 700;
            if (t == a.impacto()) llamarGuardia();
            return;
        }
        if (a == EMBESTIDA) {
            if (t <= a.impacto()) {
                rumbo = Vec3.directionFromRotation(0, getYRot());
                return;
            }
            double v = furia() ? 0.85 : 0.7;
            setDeltaMovement(rumbo.x * v, getDeltaMovement().y, rumbo.z * v);
            boolean cerca = o != null && distanceTo(o) < 3.5;
            if (cerca || horizontalCollision) {
                golpear(delante(2), 3, 90, 26, 2.6, 0.8);
                ataque = null;
                espera = 16;
                // si se estrella contra una columna, el que lo paga es él
                if (!cerca && dev.beasts.mundo.Salon.chocaColumna(this)) aturdir(64);
                else dev.beasts.mundo.Salon.agrietar(this, position(), 3.5);
            }
            return;
        }
        if (a == SALTO) {
            esperaSalto = furia() ? 90 : 160;
            if (t == a.impacto() && o != null) {
                Vec3 d = o.position().subtract(position()).multiply(1, 0, 1);
                Vec3 v = d.normalize().scale(Math.min(2.2, d.length() / 9.4));
                setDeltaMovement(v.x, 0.9, v.z);
                hasImpulse = true;
            }
            // cae: onda expansiva
            if (t == 30) {
                golpear(position(), 7, 180, 24, 1.4, 0.9);
                polvo(position(), 7);
                dev.beasts.mundo.Salon.agrietar(this, position(), 5.5);
            }
            return;
        }
        if (a == LANZAR) {
            esperaRoca = furia() ? 60 : 100;
            if (t == a.impacto() && o != null) {
                Vec3 desde = delante(2).add(0, 6, 0);
                int vuelo = (int) Math.max(12, distanceTo(o) / 1.1);
                Proyectil.lanzar(this, false, desde, o.position().add(0, 0.5, 0), vuelo);
                if (furia()) {
                    Vec3 lado = o.position().subtract(position()).cross(new Vec3(0, 1, 0)).normalize().scale(4);
                    Proyectil.lanzar(this, false, desde, o.position().add(lado), vuelo);
                    Proyectil.lanzar(this, false, desde, o.position().subtract(lado), vuelo);
                }
            }
            return;
        }
        if (t != a.impacto()) return;
        if (a == GOLPE) golpear(delante(3), 3.5, 70, 22, 1.4, 0.4);
        else if (a == APLASTAR) {
            golpear(delante(3.5), 4.5, 70, 32, 1.0, 0.8);
            polvo(delante(3.5), 3.5);
            dev.beasts.mundo.Salon.agrietar(this, delante(3.5), 3.5);
        } else if (a == PISOTON) {
            golpear(position(), 9, 180, 16, 0.8, 1.0);
            polvo(position(), 8);
            dev.beasts.mundo.Salon.agrietar(this, position(), 4.5);
        } else if (a == BARRIDO) golpear(position(), 7, 120, 18, 2.6, 0.45);
    }

    @Override
    public boolean causeFallDamage(float altura, float multiplicador, DamageSource fuente) {
        return false;
    }

    private void esporas(int t) {
        if (!(level() instanceof ServerLevel nivel)) return;
        double r = 2 + (t - 20) * 0.35;
        for (int i = 0; i < 26; i++) {
            double g = random.nextDouble() * Math.PI * 2, d = r * Math.sqrt(random.nextDouble());
            nivel.sendParticles(Beasts.ESPORA.get(), getX() + Math.cos(g) * d, getY() + random.nextDouble() * 2.5, getZ() + Math.sin(g) * d, 0, Math.cos(g), 0.1, Math.sin(g), 0.05);
        }
        if (t % 8 != 0) return;
        for (LivingEntity e : nivel.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(r, 1, r), x -> !(x instanceof BestiaEntity))) {
            if (distanceTo(e) > r + 1) continue;
            e.addEffect(new MobEffectInstance(MobEffects.POISON, 100, 1), this);
            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1), this);
        }
    }

    private void llamarGuardia() {
        if (!(level() instanceof ServerLevel nivel)) return;
        int hay = nivel.getEntitiesOfClass(Habitante.class, getBoundingBox().inflate(RADIO), g -> g.isAlive() && g.getType() == Beasts.GUARDIA.get()).size();
        for (int i = 0; hay + i < GUARDIAS; i++) {
            Vec3 p = suelo(nivel, position().add(Vec3.directionFromRotation(0, yBodyRot + (i == 0 ? 90 : -90)).scale(5)), 4);
            if (p == null) continue;
            var g = Beasts.GUARDIA.get().spawn(nivel, net.minecraft.core.BlockPos.containing(p), net.minecraft.world.entity.MobSpawnType.MOB_SUMMONED);
            if (g == null) continue;
            g.setTarget(getTarget());
            nivel.sendParticles(Beasts.DESTELLO.get(), p.x, p.y + 1.5, p.z, 50, 0.6, 1.2, 0.6, 0.1);
        }
    }

    // ---------- segunda fase ----------

    /** Ticks que lleva dentro del capullo; 0 si aún pelea. */
    public int transformando() {
        return entityData.get(TRANSFORMANDO);
    }

    // La primera "muerte" no es tal: se alza y se envuelve en un capullo.
    @Override
    public void die(DamageSource fuente) {
        if (level().isClientSide || fuente.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            super.die(fuente);
            return;
        }
        if (transformando() > 0) return;
        setHealth(1);
        ataque = null;
        entityData.set(TRANSFORMANDO, 1);
        entityData.set(EMBISTIENDO, false);
        setNoGravity(true);
        getNavigation().stop();
        alCentro();
        triggerAnim("accion", "roar");
        for (int i = 0; i < 10; i++) {
            double g = i * Math.PI / 5;
            Raiz.brotar(this, position().add(Math.cos(g) * 2.6, 0.5, Math.sin(g) * 2.6), 6 + i, 0);
        }
    }

    /** El árbol se lo lleva al centro del salón para renacer a la vista de todos. */
    private void alCentro() {
        Vec3 p = suelo(level(), casa().getBottomCenter().add(0, 1, 0), 4);
        if (p == null || !level().noBlockCollision(this, getBoundingBox().move(p.subtract(position())))) return;
        for (int v = 0; v < 2; v++) {
            if (level() instanceof ServerLevel nivel) {
                nivel.sendParticles(Beasts.DESTELLO.get(), getX(), getY() + getBbHeight() / 2, getZ(), 160, 1.2, 1.8, 1.2, 0.25);
                nivel.sendParticles(Beasts.PETALO.get(), getX(), getY() + getBbHeight() / 2, getZ(), 90, 1.2, 1.8, 1.2, 0.2);
            }
            level().playSound(null, getX(), getY(), getZ(), sonidoHada("teleport"), SoundSource.HOSTILE, 2.5F, 0.6F);
            if (v == 0) teleportTo(p.x, p.y, p.z);
        }
    }

    @Override
    public boolean hurt(DamageSource fuente, float cantidad) {
        if (transformando() > 0 && !fuente.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
        if (sentado() && !level().isClientSide && fuente.getEntity() instanceof LivingEntity o && !(o instanceof Player p && (p.isCreative() || p.isSpectator()))) levantar(o);
        return super.hurt(fuente, cantidad);
    }

    // Si se sale del mundo a mitad del capullo, al volver sigue donde estaba.
    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Capullo", transformando());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(TRANSFORMANDO, tag.getInt("Capullo"));
    }

    private void transformar() {
        ataque = null;
        int t = transformando() + 1;
        entityData.set(TRANSFORMANDO, t);
        setDeltaMovement(0, t < 60 ? 0.012 : 0, 0);
        if (!(level() instanceof ServerLevel nivel)) return;
        double medio = getY() + getBbHeight() / 2;
        if (t == 50) {
            Vec3 s = suelo(level(), position().add(0, 0.5, 0), 6);
            Escena.poner(this, Escena.Tipo.BROTE, s == null ? position() : s, 0);
        }
        // dentro del capullo se consume hasta quedar del tamaño de quien va a nacer
        var talla = getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.SCALE);
        if (talla != null && t > 62) talla.setBaseValue(1 - 0.72 * Math.min(1, (t - 62) / 34.0));
        // dos hélices que suben y un capullo de luz que se va cerrando
        for (int s = 0; s < 2; s++) {
            double g = t * 0.42 + s * Math.PI, r = 3.2 - t * 0.014;
            double h = (t * 0.16) % (getBbHeight() + 1);
            nivel.sendParticles(s == 0 ? Beasts.PETALO.get() : Beasts.DESTELLO.get(), getX() + Math.cos(g) * r, getY() + h, getZ() + Math.sin(g) * r, 4, 0.08, 0.08, 0.08, 0.01);
        }
        double cierre = Math.min(1, t / 70.0);
        for (int i = 0; i < 10 + t / 3; i++) {
            Vec3 d = new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).normalize();
            double r = 4.4 - 2.4 * cierre;
            nivel.sendParticles(Beasts.DESTELLO.get(), getX() + d.x * r * 0.8, medio + d.y * r * 1.4, getZ() + d.z * r * 0.8, 0, -d.z, 0.1, d.x, 0.1);
        }
        if (t % 20 == 0) level().playSound(null, getX(), getY(), getZ(), sonidoHada("reshape"), SoundSource.HOSTILE, 2.5F, 0.5F + t * 0.008F);
        if (t < CAPULLO) return;
        nivel.sendParticles(Beasts.PETALO.get(), getX(), medio, getZ(), 260, 0.8, 1.4, 0.8, 0.5);
        nivel.sendParticles(Beasts.DESTELLO.get(), getX(), medio, getZ(), 260, 0.8, 1.4, 0.8, 0.7);
        level().playSound(null, getX(), getY(), getZ(), sonidoHada("rebirth"), SoundSource.HOSTILE, 3, 1);
        ReyHada hada = new ReyHada(Beasts.REY_HADA.get(), nivel);
        hada.moveTo(getX(), getY(), getZ(), getYRot(), 0);
        hada.casa(casa());
        hada.setPersistenceRequired();
        hada.setTarget(getTarget());
        nivel.addFreshEntity(hada);
        hada.nacer();
        discard();
    }

    private static net.minecraft.sounds.SoundEvent sonidoHada(String tipo) {
        return net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.get(Beasts.id("entity.reborn_king." + tipo));
    }

    private void polvo(Vec3 en, double radio) {
        if (level() instanceof ServerLevel nivel) {
            var suelo = nivel.getBlockState(net.minecraft.core.BlockPos.containing(en.x, getY() - 0.5, en.z));
            if (!suelo.isAir()) nivel.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, suelo), en.x, getY() + 0.2, en.z, 160, radio / 2, 0.2, radio / 2, 0.2);
        }
    }

    @Override
    protected boolean puedeHerir(DamageSource fuente) {
        ItemStack arma = fuente.getWeaponItem();
        return fuente.getDirectEntity() instanceof LivingEntity && arma != null && Objetos.esAfilada(arma);
    }

    // Una espada sin filo rebota: sonido de acero y chispas.
    @Override
    protected void rechazar(DamageSource fuente) {
        ItemStack arma = fuente.getWeaponItem();
        if (!(fuente.getDirectEntity() instanceof LivingEntity atacante) || arma == null || !Objetos.esEspada(arma)) return;
        level().playSound(null, getX(), getY() + 2, getZ(), sonido("clash"), SoundSource.HOSTILE, 1.5F, 0.9F + random.nextFloat() * 0.2F);
        if (level() instanceof ServerLevel nivel) {
            Vec3 hacia = atacante.position().subtract(position()).multiply(1, 0, 1).normalize().scale(getBbWidth() / 2 + 0.2);
            nivel.sendParticles(ParticleTypes.CRIT, getX() + hacia.x, atacante.getEyeY(), getZ() + hacia.z, 14, 0.15, 0.15, 0.15, 0.35);
        }
    }

    @Override
    protected Ataque rugido() {
        return RUGIDO;
    }

    @Override
    protected int ticksMuerte() {
        return 70;
    }

    @Override
    protected PlayState movimiento(AnimationState<BestiaEntity> estado) {
        if (sentado()) return bucle(estado, "sit");
        if (entityData.get(EMBISTIENDO)) return bucle(estado, "charge");
        if (estado.isMoving()) return bucle(estado, isAggressive() ? "run" : "walk");
        return bucle(estado, "idle");
    }

    @Override
    protected String[] acciones() {
        return new String[]{"attack", "smash", "stomp", "sweep", "throw", "leap", "roar", "roots", "spores", "summon", "rise", "stun", "hurt"};
    }

    @Override
    public void setTarget(LivingEntity o) {
        if (sentado() && o != null) return;
        super.setTarget(o);
        setAggressive(o != null);
    }
}
