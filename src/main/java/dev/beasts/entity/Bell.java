package dev.beasts.entity;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/** Bell, la mensajera. Solo existe para quien la está viendo: la escena la crea, la mueve y se la lleva. */
public class Bell extends Personaje {
    public Bell(EntityType<?> tipo, Level nivel) {
        super(tipo, nivel, "bell");
    }
}
