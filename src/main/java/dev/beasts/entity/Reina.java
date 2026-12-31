package dev.beasts.entity;

import dev.beasts.Beasts;
import dev.beasts.mundo.Cuento;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/** La Reina Hada, unida a las raíces que la mantienen viva. Si se le habla otra vez, vuelve a contarlo. */
public class Reina extends Personaje {
    public Reina(EntityType<?> tipo, Level nivel) {
        super(tipo, nivel, "fairy_queen");
    }

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public InteractionResult interact(Player j, InteractionHand mano) {
        if (j instanceof ServerPlayer s && !Cuento.oye(s)) Cuento.contar(s, Cuento.REINA);
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide) return;
        // la savia sube del suelo hasta ella
        if (random.nextInt(5) == 0) level().addParticle(Beasts.DESTELLO.get(), getX() + (random.nextDouble() - 0.5) * 2.4, getY() + 0.1, getZ() + (random.nextDouble() - 0.5) * 2.4, 0, 0.05, 0);
        if (random.nextInt(16) == 0) level().addParticle(Beasts.PETALO.get(), getX() + (random.nextDouble() - 0.5) * 5, getY() + 4.5, getZ() + (random.nextDouble() - 0.5) * 5, 0, -0.02, 0);
    }
}
