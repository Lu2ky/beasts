package dev.beasts.entity;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;

/** Persigue al objetivo y deja que la bestia elija con qué atacar. */
public class CazarGoal extends Goal {
    private final BestiaEntity bestia;

    public CazarGoal(BestiaEntity bestia) {
        this.bestia = bestia;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        LivingEntity o = bestia.getTarget();
        return o != null && o.isAlive();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        LivingEntity o = bestia.getTarget();
        if (o == null || bestia.ataqueActual() != null) return;
        bestia.getLookControl().setLookAt(o, 30, 30);
        double distancia = Math.hypot(o.getX() - bestia.getX(), o.getZ() - bestia.getZ());
        Ataque a = bestia.elegirAtaque(o, distancia);
        if (a != null) {
            bestia.empezar(a);
        } else if (distancia > bestia.alcance() * 0.8) {
            bestia.getNavigation().moveTo(o, 1.1);
        } else {
            bestia.getNavigation().stop();
            bestia.mirar(o);
        }
    }

    @Override
    public void stop() {
        bestia.getNavigation().stop();
    }
}
