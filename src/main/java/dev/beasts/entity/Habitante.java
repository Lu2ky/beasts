package dev.beasts.entity;

import dev.beasts.Beasts;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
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

/** Los vecinos del árbol. Cualquier arma les hace daño. */
public class Habitante extends BestiaEntity {
    public enum Oficio {
        CAZADOR("ogre_hunter", 60, 4, 0.27, 9), BRUJO("ogre_shaman", 50, 2, 0.25, 11), GUARDIA("ogre_royal_guard", 70, 12, 0.25, 3.4), CRIA("ogre_child", 16, 0, 0.36, 1.8), JABALI("war_boar", 45, 4, 0.31, 2.4);

        final String id;
        final double vida, armadura, velocidad, alcance;

        Oficio(String id, double vida, double armadura, double velocidad, double alcance) {
            this.id = id;
            this.vida = vida;
            this.armadura = armadura;
            this.velocidad = velocidad;
            this.alcance = alcance;
        }

        public AttributeSupplier.Builder atributos() {
            return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, vida).add(Attributes.ARMOR, armadura)
                    .add(Attributes.MOVEMENT_SPEED, velocidad).add(Attributes.FOLLOW_RANGE, 28)
                    .add(Attributes.KNOCKBACK_RESISTANCE, this == GUARDIA ? 0.9 : 0.3).add(Attributes.STEP_HEIGHT, 1.1);
        }
    }

    private static final Ataque PUNETAZO = new Ataque("attack", 28, 14);
    private static final Ataque ESCUDAZO = new Ataque("bash", 28, 14);
    private static final Ataque MAZAZO = new Ataque("smash", 36, 20);
    private static final Ataque BARRIDO = new Ataque("sweep", 32, 17);
    private static final Ataque LANZAZO = new Ataque("throw", 32, 20);
    private static final Ataque CURAR = new Ataque("heal", 48, 24);
    private static final Ataque ENRAIZAR = new Ataque("roots", 36, 19);
    private static final Ataque ALARMA = new Ataque("alarm", 48, 12);
    private static final Ataque CORNADA = new Ataque("attack", 16, 8);
    private static final Ataque EMBISTE = new Ataque("charge", 26, 8);

    private final Oficio oficio;
    private int esperaEspecial;
    private int esperaCura;

    public Habitante(EntityType<? extends Monster> tipo, Level nivel, Oficio oficio) {
        super(tipo, nivel, oficio.id);
        this.oficio = oficio;
        xpReward = oficio == Oficio.GUARDIA ? 25 : 8;
    }

    @Override
    protected boolean esJefe() {
        return false;
    }

    @Override
    public double alcance() {
        return oficio.alcance;
    }

    @Override
    public Ataque elegirAtaque(LivingEntity o, double d) {
        if (espera > 0) return null;
        return switch (oficio) {
            case CAZADOR -> d < 3.4 ? PUNETAZO : esperaEspecial == 0 && d < 24 && hasLineOfSight(o) ? LANZAZO : null;
            case BRUJO -> esperaCura == 0 && herido() ? CURAR : esperaEspecial == 0 && d < 18 ? ENRAIZAR : null;
            case GUARDIA -> d > 4 ? null : switch (random.nextInt(3)) {
                case 0 -> ESCUDAZO;
                case 1 -> MAZAZO;
                default -> BARRIDO;
            };
            case CRIA -> d < 2.2 ? PUNETAZO : null;
            case JABALI -> d < 2.8 ? CORNADA : esperaEspecial == 0 && d > 5 && d < 14 ? EMBISTE : null;
        };
    }

    private boolean herido() {
        return level().getEntitiesOfClass(BestiaEntity.class, getBoundingBox().inflate(16)).stream().anyMatch(b -> b.isAlive() && b.getHealth() < b.getMaxHealth() * 0.8F);
    }

    @Override
    protected void customServerAiStep() {
        if (esperaEspecial > 0) esperaEspecial--;
        if (esperaCura > 0) esperaCura--;
        super.customServerAiStep();
        // El brujo y el cazador retroceden si te pegas a ellos.
        LivingEntity o = getTarget();
        if (o != null && ataque == null && (oficio == Oficio.BRUJO || oficio == Oficio.CAZADOR && espera > 0) && distanceTo(o) < 5) {
            Vec3 lejos = position().subtract(o.position()).multiply(1, 0, 1).normalize().scale(6).add(position());
            getNavigation().moveTo(lejos.x, lejos.y, lejos.z, 1.2);
        }
    }

    @Override
    protected void impacto(Ataque a, int t) {
        LivingEntity o = getTarget();
        if (a == EMBISTE) {
            esperaEspecial = 90;
            if (t >= a.impacto()) {
                Vec3 f = Vec3.directionFromRotation(0, yBodyRot);
                setDeltaMovement(f.x * 0.75, getDeltaMovement().y, f.z * 0.75);
                if (t % 3 == 0) golpear(delante(1.2), 1.5, 90, 9, 1.4, 0.45);
            }
            return;
        }
        if (t != a.impacto()) return;
        if (a == LANZAZO) {
            esperaEspecial = 50;
            if (o != null) Proyectil.disparar(this, Proyectil.Tipo.JABALINA, getEyePosition().add(0, 0.4, 0), o.getEyePosition().add(0, -0.4, 0), 1.5F);
        } else if (a == CURAR) {
            esperaCura = 200;
            if (!(level() instanceof ServerLevel nivel)) return;
            nivel.playSound(null, blockPosition(), SoundEvents.EVOKER_CAST_SPELL, SoundSource.HOSTILE, 1.5F, 0.8F);
            for (BestiaEntity b : nivel.getEntitiesOfClass(BestiaEntity.class, getBoundingBox().inflate(16), x -> x.isAlive())) {
                b.heal(b.esJefe() ? 12 : 25);
                nivel.sendParticles(Beasts.DESTELLO.get(), b.getX(), b.getY() + b.getBbHeight() / 2, b.getZ(), 24, b.getBbWidth() / 2, b.getBbHeight() / 3, b.getBbWidth() / 2, 0.05);
            }
        } else if (a == ENRAIZAR && oficio == Oficio.BRUJO) {
            esperaEspecial = 80;
            if (o == null) return;
            for (int i = 0; i < 5; i++) {
                double g = i * Math.PI * 2 / 4;
                Vec3 lado = i == 4 ? Vec3.ZERO : new Vec3(Math.cos(g) * 1.6, 0, Math.sin(g) * 1.6);
                Raiz.brotar(this, o.position().add(lado), 14 + i * 2, 7);
            }
        } else if (a == ALARMA) {
            if (o != null) for (BestiaEntity b : level().getEntitiesOfClass(BestiaEntity.class, getBoundingBox().inflate(32, 16, 32))) {
                if (!b.esJefe() && b.getTarget() == null) b.setTarget(o);
            }
        } else if (a == MAZAZO) golpear(delante(2), 2.6, 70, 15, 0.8, 0.5);
        else if (a == BARRIDO) golpear(position(), 4, 110, 10, 1.6, 0.35);
        else if (a == ESCUDAZO) golpear(delante(1.8), 2.4, 80, 9, 2, 0.35);
        else if (a == CORNADA) golpear(delante(1.2), 1.8, 80, 7, 0.9, 0.4);
        else golpear(delante(1.4), 2.2, 80, oficio == Oficio.CRIA ? 3 : oficio == Oficio.GUARDIA ? 12 : 8, 0.7, 0.3);
    }

    // El escudo del guardia para flechas y la mitad de los golpes de frente.
    @Override
    public boolean hurt(DamageSource fuente, float cantidad) {
        if (oficio == Oficio.GUARDIA && fuente.getSourcePosition() != null && !fuente.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            Vec3 hacia = fuente.getSourcePosition().subtract(position()).multiply(1, 0, 1).normalize();
            if (hacia.dot(Vec3.directionFromRotation(0, yBodyRot)) > 0.3) {
                if (level() instanceof ServerLevel nivel) {
                    nivel.playSound(null, blockPosition(), SoundEvents.SHIELD_BLOCK, SoundSource.HOSTILE, 1, 0.8F);
                    nivel.sendParticles(ParticleTypes.CRIT, getX() + hacia.x, getY() + 2, getZ() + hacia.z, 6, 0.3, 0.4, 0.3, 0.2);
                }
                if (fuente.is(DamageTypeTags.IS_PROJECTILE)) return false;
                cantidad *= 0.5F;
            }
        }
        return super.hurt(fuente, cantidad);
    }

    @Override
    protected boolean puedeHerir(DamageSource fuente) {
        return true;
    }

    @Override
    protected Ataque rugido() {
        return oficio == Oficio.CRIA ? ALARMA : null;
    }

    @Override
    protected int descanso() {
        return oficio == Oficio.CRIA || oficio == Oficio.JABALI ? 10 : 22;
    }

    @Override
    protected int ticksMuerte() {
        return oficio == Oficio.JABALI ? 28 : 52;
    }

    @Override
    protected float getSoundVolume() {
        return 1;
    }

    @Override
    public float getVoicePitch() {
        return switch (oficio) {
            case CRIA -> 1.9F;
            case BRUJO -> 1.35F;
            case CAZADOR -> 1.25F;
            default -> 1.1F;
        } + random.nextFloat() * 0.1F;
    }

    @Override
    protected SoundEvent sonido(String tipo) {
        if (oficio != Oficio.JABALI) return net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.get(Beasts.id("entity.ogre_king." + tipo));
        return switch (tipo) {
            case "hurt" -> SoundEvents.HOGLIN_HURT;
            case "death" -> SoundEvents.HOGLIN_DEATH;
            default -> SoundEvents.HOGLIN_AMBIENT;
        };
    }

    @Override
    protected PlayState movimiento(AnimationState<BestiaEntity> estado) {
        if (estado.isMoving()) return bucle(estado, isAggressive() ? "run" : "walk");
        return bucle(estado, "idle");
    }

    @Override
    protected String[] acciones() {
        return switch (oficio) {
            case CAZADOR -> new String[]{"attack", "throw", "hurt"};
            case BRUJO -> new String[]{"heal", "roots", "hurt"};
            case GUARDIA -> new String[]{"bash", "smash", "sweep", "hurt"};
            case CRIA -> new String[]{"attack", "alarm", "hurt"};
            case JABALI -> new String[]{"attack", "charge", "hurt"};
        };
    }

    @Override
    public void setTarget(LivingEntity o) {
        super.setTarget(o);
        setAggressive(o != null);
    }
}
