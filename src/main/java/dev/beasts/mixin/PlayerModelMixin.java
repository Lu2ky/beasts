package dev.beasts.mixin;

import dev.beasts.client.Porte;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Después de la pose del juego, el porte de quien lleva la armadura de Raigambre. */
@Mixin(PlayerModel.class)
public abstract class PlayerModelMixin<T extends LivingEntity> {
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void beasts$porte(T quien, float paso, float amplitud, float edad, float giro, float cabeceo, CallbackInfo ci) {
        Porte.posar((PlayerModel<?>) (Object) this, quien, paso, amplitud, edad);
    }
}
