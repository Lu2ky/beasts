package dev.beasts.entity;

import dev.beasts.Beasts;
import dev.beasts.item.Objetos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;

/** Entidad propia para que la flecha en vuelo y clavada use su modelo 3D. */
public class FlechaDienteEntity extends AbstractArrow {
    public FlechaDienteEntity(EntityType<? extends AbstractArrow> tipo, Level nivel) {
        super(tipo, nivel);
    }

    public FlechaDienteEntity(Level nivel, LivingEntity tirador, ItemStack municion, @Nullable ItemStack arma) {
        super(Beasts.FLECHA.get(), tirador, nivel, municion, arma);
    }

    public FlechaDienteEntity(Level nivel, double x, double y, double z, ItemStack municion) {
        super(Beasts.FLECHA.get(), x, y, z, nivel, municion, null);
    }

    @Override
    protected ItemStack getDefaultPickupItem() {
        return new ItemStack(Objetos.FLECHA_DIENTE.get());
    }
}
