package dev.beasts.mixin;

import dev.beasts.client.CieloMuerto;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Bajo el Bosque Muerto el cielo se cubre como si fuera a llover: también lo entienden los shaders. */
@Mixin(Level.class)
abstract class LevelMixin {
    @Inject(method = "getRainLevel", at = @At("RETURN"), cancellable = true)
    private void beasts$cubierto(float parcial, CallbackInfoReturnable<Float> c) {
        if ((Object) this instanceof ClientLevel) c.setReturnValue(Math.max(c.getReturnValue(), CieloMuerto.cubierto(parcial)));
    }
}
