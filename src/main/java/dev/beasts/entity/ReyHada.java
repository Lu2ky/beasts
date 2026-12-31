package dev.beasts.entity;

import dev.beasts.Beasts;
import dev.beasts.item.Objetos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.PlayState;

/**
 * Segunda fase del Rey Ogro. Se teletransporta antes de cada ataque y su lanza, la Raigambre,
 * cambia de forma con cada uno. Entre ataques baja al suelo: ahí es donde se le puede golpear.
 */
public class ReyHada extends BestiaEntity {
    public static final Ataque LANZA = new Ataque("cast_lanza", 32, 17);
    public static final Ataque ESPINAS = new Ataque("cast_espinas", 48, 18);
    public static final Ataque FLOR = new Ataque("cast_flor", 72, 34);
    public static final Ataque MAZA = new Ataque("cast_maza", 44, 24);
    public static final Ataque RUEDA = new Ataque("cast_rueda", 40, 20);
    /** La lanza se parte en seis flores que lanzan rayos al techo; él no se mueve hasta que acaba y se le puede golpear. */
    public static final Ataque CORRO = new Ataque("cast_corro", 20 + Flor.FIN, 20);
    private static final Ataque NACER = new Ataque("appear", 100, 100);
    public static final Ataque[] FORMAS = {LANZA, ESPINAS, FLOR, MAZA, RUEDA, CORRO};
    /** Su último aliento: cae en el trono, se levanta y lanza un rayo del que solo salva ponerse a cubierto. */
    public static final Ataque ULTIMO = new Ataque("last_beam", 212, 130);
    /** La música de peligro arranca en AVISA y tiene su golpe a los 2,7 s justos: cuando sale el rayo. */
    private static final int AVISA = 74, FLORECE = 90, APAGA = 190;
    private static final ResourceKey<DamageType> RAYO_FINAL = ResourceKey.create(Registries.DAMAGE_TYPE, Beasts.id("last_beam"));
    private static final EntityDataAccessor<Boolean> AGONIA = SynchedEntityData.defineId(ReyHada.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> PELIGRO = SynchedEntityData.defineId(ReyHada.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> FORMA = SynchedEntityData.defineId(ReyHada.class, EntityDataSerializers.INT);

    private static final double FLOR_DELANTE = 3.6;
    private Vec3 mira = Vec3.ZERO;
    private DamageSource golpeFinal;
    /** Quién lo derrotó: suyo es el botín aunque el rayo lo mate y reaparezca. */
    private java.util.UUID verdugo;
    /** Ya ha empezado su último rayo: si se descarga el salón, al volver solo le queda morir. */
    private boolean disparado;

    public ReyHada(EntityType<? extends Monster> tipo, Level nivel) {
        super(tipo, nivel, "reborn_king");
        setNoGravity(true);
        xpReward = 500;
    }

    public static AttributeSupplier.Builder atributos() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 350).add(Attributes.ARMOR, 8).add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.FOLLOW_RANGE, 48);
    }

    @Override
    protected void registerGoals() {
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, false));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder datos) {
        super.defineSynchedData(datos);
        datos.define(FORMA, 0);
        datos.define(AGONIA, false);
        datos.define(PELIGRO, false);
    }

    public int forma() {
        return entityData.get(FORMA);
    }

    public void nacer() {
        empezar(NACER);
        Escena.nace(this);
    }

    @Override
    public boolean aturdir(int ticks) {
        return !agonia() && !naciendo() && super.aturdir(ticks);
    }

    private boolean naciendo() {
        return ataque == NACER;
    }

    @Override
    public void empezar(Ataque a) {
        for (int i = 0; i < FORMAS.length; i++) if (FORMAS[i] == a) {
            entityData.set(FORMA, i);
            sonar("reshape", 1.2F, 0.85F + i * 0.12F);
            if (getTarget() != null) mira = getTarget().position().add(0, 1, 0);
        }
        super.empezar(a);
    }

    private void sonar(String tipo, float volumen, float tono) {
        level().playSound(null, getX(), getY(), getZ(), sonido(tipo), SoundSource.HOSTILE, volumen * 1.6F, tono);
    }

    private Vec3 punta() {
        return position().add(0, 2.2, 0).add(Vec3.directionFromRotation(0, yBodyRot).scale(1.2));
    }

    // ---------- vuelo y teletransporte ----------

    @Override
    protected void customServerAiStep() {
        if (!(level() instanceof ServerLevel nivel)) return;
        dev.beasts.mundo.Salon.vive(this);
        if (agonia()) {
            agonizar(nivel);
            return;
        }
        if (!naciendo() && sigueAturdido()) {
            Vec3 s = suelo(level(), position(), 14);
            setDeltaMovement(0, Math.max(-0.35, Math.min(0.35, ((s == null ? casa().getY() : s.y) + 0.2 - getY()) * 0.18)), 0);
            return;
        }
        super.customServerAiStep();
        if (tickCount % 4 == 0) nivel.sendParticles(Beasts.PETALO.get(), getX(), getY() + 1.6, getZ(), 1, 0.7, 0.6, 0.7, 0.02);
        LivingEntity o = getTarget();
        if (ataque == null && espera == 0 && o != null) {
            Ataque siguiente = FORMAS[(forma() + 1) % FORMAS.length];
            if (siguiente != MAZA) teletransportar(o, siguiente == CORRO ? 8 : RADIO - 6);
            mirar(o);
            empezar(siguiente);
        }
        if (ataque == MAZA && tickAtaque >= 14) return;
        // Flota mientras ataca y baja a descansar después.
        Vec3 suelo = suelo(level(), position(), 14);
        double meta = (suelo == null ? casa().getY() : suelo.y) + (naciendo() ? tickAtaque < 44 ? 0.8 : tickAtaque < 74 ? 0.1 : 2.6 : ataque != null && ataque != CORRO ? 2.6 : 0.2);
        double dy = Math.max(-0.35, Math.min(0.35, (meta - getY()) * 0.18));
        setDeltaMovement(getDeltaMovement().x * 0.8, dy, getDeltaMovement().z * 0.8);
        if (o != null && ataque == null) mirar(o);
    }

    /** Aparece en cualquier punto libre de la arena, sin quedar pegado al jugador. */
    private void teletransportar(LivingEntity o, double lejos) {
        for (int i = 0; i < 30; i++) {
            double g = random.nextDouble() * Math.PI * 2, r = Math.sqrt(random.nextDouble()) * lejos;
            Vec3 p = suelo(level(), casa().getBottomCenter().add(Math.cos(g) * r, 1, Math.sin(g) * r), 8);
            if (p == null || p.distanceTo(o.position()) < 6) continue;
            if (saltarA(p.add(0, 2, 0))) return;
        }
    }

    private boolean saltarA(Vec3 p) {
        if (!level().noCollision(this, getBoundingBox().move(p.subtract(position())))) return false;
        estela(position());
        sonar("teleport", 1, 0.95F + random.nextFloat() * 0.15F);
        teleportTo(p.x, p.y, p.z);
        estela(p);
        return true;
    }

    /** Remolino de luz y pétalos donde desaparece y donde aparece. */
    private void estela(Vec3 p) {
        if (!(level() instanceof ServerLevel nivel)) return;
        for (int i = 0; i < 36; i++) {
            double g = i * 0.52, h = i * 0.09, r = 1.1 - i * 0.022;
            nivel.sendParticles(i % 3 == 0 ? Beasts.PETALO.get() : Beasts.DESTELLO.get(), p.x + Math.cos(g) * r, p.y + h, p.z + Math.sin(g) * r, 0, -Math.sin(g), 0.4, Math.cos(g), 0.12);
        }
    }

    // ---------- ataques ----------

    @Override
    protected void impacto(Ataque a, int t) {
        if (!(level() instanceof ServerLevel nivel)) return;
        LivingEntity o = getTarget();
        if (a == LANZA) {
            if (t < 17) reunir(nivel, 3);
            if (t == 17 && o != null) {
                sonar("lance", 1.3F, 1);
                Vec3 hasta = o.getEyePosition().add(0, -0.5, 0);
                Vec3 lado = hasta.subtract(position()).cross(new Vec3(0, 1, 0)).normalize().scale(3);
                Proyectil.disparar(this, Proyectil.Tipo.LANZA, punta(), hasta, 2.1F);
                if (furia()) for (int s = -1; s <= 1; s += 2) Proyectil.disparar(this, Proyectil.Tipo.LANZA, punta(), hasta.add(lado.scale(s)), 2.1F);
            }
        } else if (a == ESPINAS) {
            if (t >= 14 && t <= (furia() ? 42 : 34) && t % 2 == 0 && o != null) {
                double g = t * 0.9;
                Vec3 eje = Vec3.directionFromRotation(0, yBodyRot + 90);
                // salen del halo que gira sobre su cabeza
                Vec3 desde = position().add(0, 5.3, 0).add(eje.scale(Math.cos(g) * 1.2)).add(0, Math.sin(g) * 1.1, 0);
                nivel.sendParticles(Beasts.DESTELLO.get(), desde.x, desde.y, desde.z, 5, 0.1, 0.1, 0.1, 0.05);
                sonar("thorn", 0.6F, 1 + random.nextFloat() * 0.4F);
                // apunta un poco por delante de donde corre el jugador
                Vec3 adelanto = o.getKnownMovement().multiply(1, 0, 1).scale(desde.distanceTo(o.position()) / 1.5 * 0.6);
                Proyectil.disparar(this, Proyectil.Tipo.ESPINA, desde, o.getEyePosition().add(0, -0.6, 0).add(adelanto), 1.5F);
            }
        } else if (a == FLOR) {
            if (t < a.impacto()) {
                reunir(nivel, 6);
                if (o != null) mira = mira.lerp(o.position().add(0, 1, 0), 0.25);
            } else if (t <= 60) rayo(nivel, o, t);
            if (t == a.impacto()) sonar("beam", 1.5F, 1);
        } else if (a == MAZA) {
            if (t == 2 && o != null && !saltarA(o.position().add(0, 6, 0))) saltarA(o.position().add(0, 3, 0));
            if (t < 14) {
                setDeltaMovement(0, 0, 0);
                aro(nivel, suelo(level(), position(), 14), 5);
            } else if (t < a.impacto()) setDeltaMovement(0, -1.1, 0);
            if (t == a.impacto()) {
                setDeltaMovement(Vec3.ZERO);
                sonar("mace", 1.6F, 0.8F);
                golpear(position(), 5, 180, 22, 1.4, 0.55);
                nivel.sendParticles(ParticleTypes.EXPLOSION, getX(), getY(), getZ(), 4, 1.5, 0.2, 1.5, 0);
                for (int anillo = 1; anillo <= (furia() ? 4 : 3); anillo++) {
                    int n = 5 + anillo * 4;
                    for (int i = 0; i < n; i++) {
                        double g = i * Math.PI * 2 / n + anillo;
                        Raiz.brotar(this, position().add(Math.cos(g) * anillo * 3, 0.5, Math.sin(g) * anillo * 3), anillo * 7, 10);
                    }
                }
            }
        } else if (a == RUEDA) {
            if (t < a.impacto()) reunir(nivel, 3);
            if (t == a.impacto() || furia() && t == a.impacto() + 9) {
                sonar("wheel", 1.3F, 1);
                int n = furia() ? 8 : 6;
                for (int i = 0; i < n; i++) {
                    double g = i * Math.PI * 2 / n + (t == a.impacto() ? 0 : Math.PI / n) + Math.toRadians(yBodyRot + 90);
                    Vec3 desde = position().add(0, -1.4, 0);
                    Vec3 s = suelo(level(), desde, 10);
                    if (s != null) desde = s.add(0, 1, 0);
                    Proyectil.disparar(this, Proyectil.Tipo.RUEDA, desde, desde.add(Math.cos(g), 0, Math.sin(g)), 0.9F);
                }
            }
        } else if (a == CORRO) {
            setDeltaMovement(0, getDeltaMovement().y, 0);
            if (t < a.impacto()) reunir(nivel, 4);
            if (t == a.impacto()) {
                sonar("ring", 1.5F, 1);
                Vec3 p = position().add(0, 5.3, 0);
                nivel.sendParticles(Beasts.PETALO.get(), p.x, p.y, p.z, 60, 0.3, 0.2, 0.3, 0.3);
                // una de las seis apunta al jugador
                Flor.corro(this, o == null ? Math.toRadians(yBodyRot + 90) : Math.atan2(o.getZ() - getZ(), o.getX() - getX()));
            }
            if (t == a.impacto() + Flor.DISPARA) sonar("beams", 2, 1);
        } else if (a == NACER) {
            if (t > 58 && t < 76) reunir(nivel, 4);
            if (t == 57) {
                // la mano toca el suelo: de ahí sale el bosque
                dev.beasts.mundo.Salon.sonar(level(), position(), "memory", 3, 1);
                for (int i = 0; i < 48; i++) {
                    double g = i * Math.PI / 24;
                    nivel.sendParticles(Beasts.DESTELLO.get(), getX() + Math.cos(g), getY() + 0.15, getZ() + Math.sin(g), 0, Math.cos(g), 0.05, Math.sin(g), 0.5);
                }
            }
            if (t == 38) {
                estela(position());
                nivel.sendParticles(Beasts.PETALO.get(), getX(), getY() + 1.5, getZ(), 120, 0.4, 0.6, 0.4, 0.35);
            }
        }
    }

    /** Chispas que convergen en la punta de la lanza. */
    private void reunir(ServerLevel nivel, int cuantas) {
        Vec3 p = ataque == FLOR ? delante(FLOR_DELANTE).add(0, 2.1, 0) : ataque == CORRO ? position().add(0, 5.3, 0) : punta();
        for (int i = 0; i < cuantas; i++) {
            Vec3 d = new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).normalize();
            nivel.sendParticles(Beasts.DESTELLO.get(), p.x + d.x * 2.4, p.y + d.y * 2.4, p.z + d.z * 2.4, 0, -d.x, -d.y, -d.z, 0.16);
        }
    }

    private void aro(ServerLevel nivel, Vec3 centro, double radio) {
        if (centro == null) return;
        for (int i = 0; i < 20; i++) {
            double g = i * Math.PI / 10 + tickAtaque * 0.1;
            nivel.sendParticles(Beasts.DESTELLO.get(), centro.x + Math.cos(g) * radio, centro.y + 0.15, centro.z + Math.sin(g) * radio, 1, 0, 0, 0, 0);
        }
    }

    /** Rayo que barre despacio hacia el jugador: hay que correr de lado o cubrirse. */
    private void rayo(ServerLevel nivel, LivingEntity o, int t) {
        if (o != null) {
            mira = mira.lerp(o.position().add(0, 1, 0), furia() ? 0.12 : 0.08);
            float yaw = (float) (Math.toDegrees(Math.atan2(mira.z - getZ(), mira.x - getX())) - 90);
            setYRot(yaw);
            yBodyRot = yaw;
            yHeadRot = yaw;
        }
        Vec3 desde = punta();
        Vec3 dir = mira.subtract(desde).normalize();
        HitResult pared = nivel.clip(new ClipContext(desde, desde.add(dir.scale(32)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        double largo = pared.getLocation().distanceTo(desde);
        Vec3 lado = dir.cross(new Vec3(0, 1, 0)).normalize(), arriba = lado.cross(dir);
        for (double d = FLOR_DELANTE - 1.2; d < largo; d += 0.5) {   // se ve nacer del centro de la flor
            double g = d * 1.3 + t * 0.9;
            Vec3 c = desde.add(dir.scale(d));
            Vec3 h = c.add(lado.scale(Math.cos(g) * 0.45)).add(arriba.scale(Math.sin(g) * 0.45));
            nivel.sendParticles(Beasts.DESTELLO.get(), c.x, c.y, c.z, 1, 0.05, 0.05, 0.05, 0);
            nivel.sendParticles(((int) (d * 2)) % 4 == 0 ? Beasts.PETALO.get() : Beasts.DESTELLO.get(), h.x, h.y, h.z, 1, 0, 0, 0, 0);
        }
        Vec3 fin = pared.getLocation();
        nivel.sendParticles(Beasts.PETALO.get(), fin.x, fin.y, fin.z, 6, 0.2, 0.2, 0.2, 0.15);
        if (t % 4 != 0) return;
        for (LivingEntity e : nivel.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(32), x -> !(x instanceof BestiaEntity) && x.isAlive())) {
            Vec3 v = e.getBoundingBox().getCenter().subtract(desde);
            double avance = v.dot(dir);
            // pegado al hada, por detrás de la flor, no hay rayo
            if (avance > FLOR_DELANTE - 1.4 && avance < largo + 1 && v.subtract(dir.scale(avance)).length() < 1.1) e.hurt(damageSources().indirectMagic(this, this), furia() ? 9 : 7);
        }
    }

    // ---------- último aliento ----------

    /** Entre que lo derrotan y su último rayo: ya no se le puede herir. */
    public boolean agonia() {
        return entityData.get(AGONIA);
    }

    /** Se ha puesto en pie y va a lanzar el último rayo. */
    public boolean peligro() {
        return entityData.get(PELIGRO);
    }

    // El golpe que lo mataría no lo mata: gasta lo que le queda en un último rayo y solo entonces muere.
    @Override
    public void die(DamageSource fuente) {
        if (level().isClientSide || fuente.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || golpeFinal != null) {
            super.die(fuente);
            return;
        }
        if (agonia()) return;
        setHealth(1);
        Player autor = fuente.getEntity() instanceof Player p ? p : lastHurtByPlayer;
        verdugo = autor == null ? null : autor.getUUID();
        entityData.set(AGONIA, true);
        ataque = null;
    }

    @Override
    public boolean hurt(DamageSource fuente, float cantidad) {
        if (agonia() && !fuente.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
        return super.hurt(fuente, cantidad);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Agonia", agonia());
        tag.putBoolean("Disparado", disparado);
        if (verdugo != null) tag.putUUID("Verdugo", verdugo);
    }

    // Si se sale del mundo a mitad, al volver empieza de nuevo su último aliento.
    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(AGONIA, tag.getBoolean("Agonia"));
        disparado = tag.getBoolean("Disparado");
        if (tag.hasUUID("Verdugo")) verdugo = tag.getUUID("Verdugo");
    }

    /** El asiento del trono, al fondo del salón; si no hay trono, el suelo que tenga debajo. */
    private Vec3 trono() {
        // el trono está girado y entre sus bloques queda algún hueco: se busca un punto firme del asiento
        for (double k : new double[]{19, 18.8, 19.2, 18.5, 19.5, 18.2, 17.9}) for (double l : new double[]{0, 0.4, -0.4, 0.8, -0.8}) {
            Vec3 p = enTrono(k, l, 2);
            if (esAsiento(p) && level().noCollision(this, getBoundingBox().move(p.subtract(position())))) return p;
        }
        Vec3 s = suelo(level(), position(), 20);
        return s == null ? position() : s;
    }

    private void agonizar(ServerLevel nivel) {
        marcador(0);
        setDeltaMovement(Vec3.ZERO);
        if (ataque != ULTIMO && disparado) {
            acabar(nivel);
            return;
        }
        if (ataque != ULTIMO) {
            nivel.getEntitiesOfClass(Proyectil.class, getBoundingBox().inflate(48), p -> p.getOwner() == this).forEach(p -> p.discard());
            Vec3 p = trono();
            estela(position());
            sonar("teleport", 1.2F, 0.7F);
            teleportTo(p.x, p.y, p.z);
            estela(p);
            encarar(casa().getBottomCenter().distanceTo(p) > 4 ? casa().getBottomCenter() : p.add(Vec3.directionFromRotation(0, yBodyRot)), 1);
            despertar();
            empezar(ULTIMO);
        }
        int t = ++tickAtaque;
        Player o = nivel.getNearestPlayer(getX(), getY(), getZ(), 64, EntitySelector.NO_CREATIVE_OR_SPECTATOR);
        Vec3 blanco = o == null ? position().add(Vec3.directionFromRotation(0, yBodyRot).scale(20)) : o.getBoundingBox().getCenter();
        if (t == 7) sonar("fall", 1.5F, 1);
        if (t == AVISA) entityData.set(PELIGRO, true);
        if (t == 67) sonar("hurt", 1, 0.8F);
        if (t < FLORECE && t % 3 == 0) nivel.sendParticles(Beasts.PETALO.get(), getX(), getY() + 1.4, getZ(), 1, 0.5, 0.4, 0.5, 0.02);
        if (t == FLORECE) {
            sonar("gather", 2, 1);
            mira = blanco;
        }
        if (t > FLORECE && t < ULTIMO.impacto()) {
            encarar(blanco, 0.25F);
            mira = mira.lerp(blanco, 0.5);
            Vec3 f = flor();
            for (int i = 0; i < 14; i++) {
                Vec3 d = new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).normalize().scale(4.5);
                chispa(nivel, i % 4 == 0 ? Beasts.PETALO.get() : Beasts.DESTELLO.get(), f.add(d), d.normalize().scale(-1), 0.3);
            }
            // un hilo de luz avisa de a quién apunta y de qué lo tapa
            if (t > FLORECE + 12 && t % 2 == 0) {
                Vec3 fin = tope(nivel, f, mira);
                Vec3 d = fin.subtract(f);
                for (double k = 0; k < d.length(); k += 0.8) chispa(nivel, Beasts.DESTELLO.get(), f.add(d.normalize().scale(k)), Vec3.ZERO, 0);
            }
        }
        if (t == ULTIMO.impacto()) {
            disparado = true;
            sonar("last_beam", 3, 1);
        }
        if (t >= ULTIMO.impacto() && t < APAGA) {
            // sigue al jugador más deprisa de lo que se puede correr
            mira = mira.lerp(blanco, 0.4);
            encarar(mira, 0.6F);
            rayoFinal(nivel, t);
        }
        if (t == APAGA) dev.beasts.mundo.Salon.parte(this);
        if (t >= ULTIMO.duracion()) acabar(nivel);
    }

    private void acabar(ServerLevel nivel) {
        ataque = null;
        Player autor = verdugo == null ? null : nivel.getPlayerByUUID(verdugo);
        golpeFinal = autor == null ? damageSources().magic() : damageSources().playerAttack(autor);
        if (autor != null) setLastHurtByPlayer(autor);
        entityData.set(AGONIA, false);
        setHealth(0);
        die(golpeFinal);
    }

    private void encarar(Vec3 a, float cuanto) {
        float yaw = net.minecraft.util.Mth.rotLerp(cuanto, yBodyRot, (float) (Math.toDegrees(Math.atan2(a.z - getZ(), a.x - getX())) - 90));
        setYRot(yaw);
        yBodyRot = yaw;
        yHeadRot = yaw;
    }

    private Vec3 flor() {
        return delante(FLOR_DELANTE - 1).add(0, 2.1, 0);
    }

    /** Dónde choca la línea que va del rayo hacia ese punto, siguiendo más allá si nada la para. */
    private Vec3 tope(ServerLevel nivel, Vec3 desde, Vec3 hacia) {
        return nivel.clip(new ClipContext(desde, desde.add(hacia.subtract(desde).normalize().scale(56)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getLocation();
    }

    private boolean expuesto(ServerLevel nivel, Vec3 desde, Vec3 punto) {
        return nivel.clip(new ClipContext(desde, punto, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getType() == HitResult.Type.MISS;
    }

    /** Las partículas del rayo se ven desde todo el salón, no solo a 32 bloques. */
    private static void chispa(ServerLevel nivel, ParticleOptions tipo, Vec3 p, Vec3 v, double rapidez) {
        for (ServerPlayer j : nivel.players()) nivel.sendParticles(j, tipo, true, p.x, p.y, p.z, 0, v.x, v.y, v.z, rapidez);
    }

    private void rayoFinal(ServerLevel nivel, int t) {
        Vec3 desde = flor(), fin = tope(nivel, desde, mira), dir = fin.subtract(desde).normalize();
        double largo = fin.distanceTo(desde);
        Vec3 lado = dir.cross(new Vec3(0, 1, 0)).normalize(), arriba = lado.cross(dir);
        for (double d = 0.4; d < largo; d += 0.55) {
            Vec3 c = desde.add(dir.scale(d));
            for (ServerPlayer j : nivel.players()) nivel.sendParticles(j, Beasts.DESTELLO.get(), true, c.x, c.y, c.z, 6, 0.2, 0.2, 0.2, 0.03);
            for (int s = 0; s < 3; s++) {
                double g = d * 1.4 - t * 0.55 + s * Math.PI * 2 / 3;
                chispa(nivel, s == 0 ? Beasts.PETALO.get() : Beasts.DESTELLO.get(), c.add(lado.scale(Math.cos(g) * 1.05)).add(arriba.scale(Math.sin(g) * 1.05)), Vec3.ZERO, 0);
            }
        }
        dev.beasts.mundo.Salon.muerde(this, fin);
        nivel.sendParticles(Beasts.PETALO.get(), fin.x, fin.y, fin.z, 24, 0.5, 0.5, 0.5, 0.35);
        if (t % 4 == 0) nivel.sendParticles(ParticleTypes.EXPLOSION, fin.x, fin.y, fin.z, 1, 0.3, 0.3, 0.3, 0);
        // ni armadura, ni escudo, ni encantamientos: solo salva tener algo sólido en medio
        DamageSource dano = damageSources().source(RAYO_FINAL, this);
        for (LivingEntity e : nivel.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(56), x -> !(x instanceof BestiaEntity) && x.isAlive())) {
            Vec3 centro = e.getBoundingBox().getCenter(), v = centro.subtract(desde);
            double avance = v.dot(dir);
            if (avance < -1 || avance > largo + 0.5 || v.subtract(dir.scale(avance)).length() > 1.5) continue;
            if (expuesto(nivel, desde, centro) || expuesto(nivel, desde, e.getEyePosition())) e.hurt(dano, 100000);
        }
    }

    // ---------- reglas ----------

    @Override
    protected boolean puedeHerir(DamageSource fuente) {
        return !naciendo() && fuente.getDirectEntity() instanceof LivingEntity && fuente.getWeaponItem() != null && Objetos.esAfilada(fuente.getWeaponItem());
    }

    @Override
    protected int descanso() {
        return furia() ? 28 : 45;
    }

    @Override
    protected Ataque rugido() {
        return null;
    }

    @Override
    public double alcance() {
        return 0;
    }

    @Override
    public Ataque elegirAtaque(LivingEntity objetivo, double distancia) {
        return null;
    }

    @Override
    public boolean causeFallDamage(float altura, float multiplicador, DamageSource fuente) {
        return false;
    }

    @Override
    protected int ticksMuerte() {
        return 100;
    }

    @Override
    protected void tickDeath() {
        setDeltaMovement(Vec3.ZERO);
        if (level() instanceof ServerLevel nivel) {
            nivel.sendParticles(Beasts.PETALO.get(), getX(), getY() + 1.5 + deathTime * 0.025, getZ(), 3 + deathTime / 12, 0.4, 0.6, 0.4, 0.08);
            if (deathTime == 90) nivel.sendParticles(Beasts.DESTELLO.get(), getX(), getY() + 4, getZ(), 160, 0.3, 0.3, 0.3, 0.5);
        }
        super.tickDeath();
    }

    @Override
    protected PlayState movimiento(AnimationState<BestiaEntity> estado) {
        return bucle(estado, "idle");
    }

    @Override
    protected String[] acciones() {
        return new String[]{"appear", "cast_lanza", "cast_espinas", "cast_flor", "cast_maza", "cast_rueda", "cast_corro", "last_beam", "stun", "hurt"};
    }
}
