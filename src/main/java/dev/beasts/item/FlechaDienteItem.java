package dev.beasts.item;

import dev.beasts.entity.FlechaDienteEntity;
import net.minecraft.core.Direction;
import net.minecraft.core.Position;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;

public class FlechaDienteItem extends ArrowItem {
    public FlechaDienteItem(Properties p) {
        super(p);
    }

    @Override
    public AbstractArrow createArrow(Level nivel, ItemStack municion, LivingEntity tirador, @Nullable ItemStack arma) {
        AbstractArrow flecha = new FlechaDienteEntity(nivel, tirador, municion.copyWithCount(1), arma);
        flecha.setBaseDamage(3.5);
        return flecha;
    }

    // Desde un dispensador.
    @Override
    public Projectile asProjectile(Level nivel, Position pos, ItemStack pila, Direction direccion) {
        FlechaDienteEntity flecha = new FlechaDienteEntity(nivel, pos.x(), pos.y(), pos.z(), pila.copyWithCount(1));
        flecha.setBaseDamage(3.5);
        flecha.pickup = AbstractArrow.Pickup.ALLOWED;
        return flecha;
    }
}
