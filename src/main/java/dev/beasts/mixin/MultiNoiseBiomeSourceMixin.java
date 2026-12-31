package dev.beasts.mixin;

import dev.beasts.mundo.BosqueMuerto;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MultiNoiseBiomeSource.class)
abstract class MultiNoiseBiomeSourceMixin implements BosqueMuerto.Fuente {
    @Unique
    private volatile BosqueMuerto.Zona beasts$zona;

    @Override
    public void beasts$zona(BosqueMuerto.Zona z) {
        beasts$zona = z;
    }

    @Override
    public BosqueMuerto.Zona beasts$zona() {
        return beasts$zona;
    }

    @Inject(method = "getNoiseBiome(IIILnet/minecraft/world/level/biome/Climate$Sampler;)Lnet/minecraft/core/Holder;", at = @At("RETURN"), cancellable = true)
    private void beasts$bosque(int x, int y, int z, Climate.Sampler s, CallbackInfoReturnable<Holder<Biome>> c) {
        BosqueMuerto.Zona zona = beasts$zona;
        if (zona != null) c.setReturnValue(zona.bioma(x, y, z, c.getReturnValue()));
    }
}
