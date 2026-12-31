package dev.beasts.mixin;

import dev.beasts.mundo.BosqueMuerto;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Set;

/** Los dos bosques cuentan como biomas del mundo: así se plantan sus árboles y /locate los encuentra. */
@Mixin(BiomeSource.class)
abstract class BiomeSourceMixin {
    @Inject(method = "possibleBiomes", at = @At("RETURN"), cancellable = true)
    private void beasts$bosque(CallbackInfoReturnable<Set<Holder<Biome>>> c) {
        if (this instanceof BosqueMuerto.Fuente f && f.beasts$zona() != null) c.setReturnValue(f.beasts$zona().biomas());
    }
}
