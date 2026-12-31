package dev.beasts.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.beasts.entity.Flor;
import dev.beasts.entity.Proyectil;
import dev.beasts.entity.Raiz;
import dev.beasts.item.Objetos;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** Cómo se ven los proyectiles, las raíces y las partículas del árbol. */
final class ArbolRenderers {
    private ArbolRenderers() {
    }

    private static void objeto(ItemStack pila, PoseStack pose, MultiBufferSource buffer, int luz, int id) {
        var mc = Minecraft.getInstance();
        mc.getItemRenderer().renderStatic(pila, ItemDisplayContext.NONE, luz, OverlayTexture.NO_OVERLAY, pose, buffer, mc.level, id);
    }

    static class DeProyectil extends EntityRenderer<Proyectil> {
        DeProyectil(EntityRendererProvider.Context c) {
            super(c);
        }

        @Override
        public void render(Proyectil p, float yaw, float parcial, PoseStack pose, MultiBufferSource buffer, int luz) {
            float t = p.tickCount + parcial;
            pose.pushPose();
            pose.translate(0, p.getBbHeight() / 2, 0);
            Proyectil.Tipo tipo = p.tipo();
            switch (tipo) {
                case ROCA, FUEGO -> {
                    pose.mulPose(Axis.YP.rotationDegrees(t * 14));
                    pose.mulPose(Axis.XP.rotationDegrees(t * 19));
                    pose.scale(1.3F, 1.3F, 1.3F);
                }
                case RUEDA -> {
                    // gira tumbada, como una sierra
                    pose.mulPose(Axis.XP.rotationDegrees(90));
                    pose.mulPose(Axis.ZP.rotationDegrees(t * 42));
                    pose.scale(1.1F, 1.1F, 1.1F);
                }
                default -> {
                    Vec3 v = p.getDeltaMovement();
                    pose.mulPose(Axis.YP.rotation((float) Mth.atan2(v.x, v.z)));
                    pose.mulPose(Axis.XP.rotation((float) (Math.PI / 2 - Mth.atan2(v.y, v.horizontalDistance()))));
                    pose.mulPose(Axis.YP.rotationDegrees(t * (tipo == Proyectil.Tipo.LANZA ? 30 : 12)));
                    float e = tipo == Proyectil.Tipo.LANZA ? 1.35F : 0.9F;
                    pose.scale(e, e, e);
                }
            }
            boolean brilla = tipo != Proyectil.Tipo.ROCA && tipo != Proyectil.Tipo.JABALINA;
            objeto(p.getItem(), pose, buffer, brilla ? LightTexture.FULL_BRIGHT : luz, p.getId());
            pose.popPose();
        }

        @Override
        public ResourceLocation getTextureLocation(Proyectil p) {
            return TextureAtlas.LOCATION_BLOCKS;
        }
    }

    static class DeRaiz extends EntityRenderer<Raiz> {
        DeRaiz(EntityRendererProvider.Context c) {
            super(c);
        }

        @Override
        public void render(Raiz r, float yaw, float parcial, PoseStack pose, MultiBufferSource buffer, int luz) {
            float h = r.altura(parcial);
            if (h <= 0) return;
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(r.getYRot() + (1 - h) * 140));
            pose.scale(1.25F, 1.25F, 1.25F);
            pose.translate(0, 0.5 - (1 - h) * 2.1, 0);
            objeto(new ItemStack(Objetos.RAIZ.get()), pose, buffer, luz, r.getId());
            pose.popPose();
        }

        @Override
        public ResourceLocation getTextureLocation(Raiz r) {
            return TextureAtlas.LOCATION_BLOCKS;
        }
    }

    /** Corazón, flores y lo que cae del techo. La sombra crece según se acerca lo que cae. */
    static class DeEscena extends EntityRenderer<dev.beasts.entity.Escena> {
        DeEscena(EntityRendererProvider.Context c) {
            super(c);
        }

        @Override
        public void render(dev.beasts.entity.Escena s, float yaw, float parcial, PoseStack pose, MultiBufferSource buffer, int luz) {
            float t = s.edad(parcial);
            pose.pushPose();
            switch (s.tipo()) {
                case CORAZON -> {
                    float e = s.latido(parcial) * 0.95F;
                    pose.translate(0, 0.9, 0);
                    pose.mulPose(Axis.YP.rotationDegrees(180 - s.getYRot()));
                    pose.scale(e, e, e);
                    objeto(new ItemStack(Objetos.CORAZON.get()), pose, buffer, s.abierto() ? LightTexture.FULL_BRIGHT : s.dormido() ? luz : LightTexture.pack(10, 10), s.getId());
                }
                case CURA, BOMBA -> {
                    boolean cura = s.tipo() == dev.beasts.entity.Escena.Tipo.CURA;
                    float m = s.mecha(parcial), e = s.abierta(parcial) * (cura ? 1.15F + 0.05F * Mth.sin(t * 0.12F) : 0.95F + 0.04F * Mth.sin(t * 0.2F) + m * 0.75F + (m > 0 ? 0.08F * Mth.sin(t * 2.6F) : 0));
                    pose.translate(0, 0.14, 0);
                    pose.mulPose(Axis.YP.rotationDegrees(s.getYRot() + (cura ? t * 1.2F : 0)));
                    pose.mulPose(Axis.XP.rotationDegrees(90));
                    pose.scale(e, e, e);
                    objeto(new ItemStack((cura ? Objetos.CURA : Objetos.BOMBA).get()), pose, buffer, cura || m > 0 ? LightTexture.FULL_BRIGHT : LightTexture.pack(11, 11), s.getId());
                }
                case BROTE -> {
                    float u = s.nacido(parcial), talla, abre;
                    if (u < 0) {
                        // brota abierto alrededor del ogro y se cierra sobre él
                        float g = Mth.clamp(t / dev.beasts.entity.Escena.CIERRE, 0, 1), suave = g * g * (3 - 2 * g);
                        talla = 0.4F + 2.3F * Mth.sin(Math.min(1, g * 1.5F) * Mth.HALF_PI);
                        abre = 74 * (1 - suave);
                    } else {
                        // tres latidos, cada uno más fuerte, y se aprieta; luego se abre de golpe y se deshoja
                        float pulso = 0;
                        for (int k = 0; k < 3; k++) {
                            float a = (u - new float[]{8, 20, 31}[k]) / 7;
                            if (a > 0 && a < 1) pulso = (0.06F + 0.04F * k) * Mth.sin(a * Mth.PI);
                        }
                        float g = Mth.clamp((u - dev.beasts.entity.Escena.ABRE_FLOR) / 9, 0, 1), fin = Mth.clamp((u - dev.beasts.entity.Escena.DESHOJA) / 36, 0, 1);
                        talla = (2.7F - 1.25F * Mth.clamp(u / 36, 0, 1)) * (1 + pulso) * (1 - 0.32F * g) * (1 - fin * fin);
                        abre = 79 * (1 - (1 - g) * (1 - g) * (1 - g)) + 12 * Mth.sin(g * Mth.PI) + 6 * fin + (g == 0 ? Mth.sin(u * 1.9F) * u * 0.05F : 0);
                    }
                    int brillo = LightTexture.pack(u >= 0 && u < dev.beasts.entity.Escena.ABRE_FLOR ? 13 : 11, LightTexture.sky(luz));
                    ItemStack petalo = new ItemStack(Objetos.PETALO.get());
                    for (int i = 0; i < 12; i++) {
                        boolean fuera = i % 2 == 0;
                        float e = talla * (fuera ? 1 : 0.9F);
                        pose.pushPose();
                        pose.translate(0, abre / 79 * 0.42F * talla, 0);
                        pose.mulPose(Axis.YP.rotationDegrees(s.getYRot() + i * 30));
                        pose.mulPose(Axis.XP.rotationDegrees(fuera ? abre : abre * 0.86F));
                        pose.scale(e, e, e);
                        pose.translate(0, 1.3125F, 0);
                        objeto(petalo, pose, buffer, brillo, s.getId());
                        pose.popPose();
                    }
                }
                case RAMA -> {
                    boolean clavada = t > dev.beasts.entity.Escena.AVISO + dev.beasts.entity.Escena.CAE;
                    pose.translate(0, s.altura(parcial) + 1.6, 0);
                    pose.mulPose(Axis.YP.rotationDegrees(s.getYRot() + (clavada ? 0 : (dev.beasts.entity.Escena.AVISO + dev.beasts.entity.Escena.CAE - t) * 5)));
                    pose.mulPose(Axis.ZP.rotationDegrees(t < dev.beasts.entity.Escena.AVISO ? Mth.sin(t * 1.7F) * 4 : 9));
                    pose.scale(2.3F, 2.3F, 2.3F);
                    objeto(new ItemStack(Objetos.RAMA.get()), pose, buffer, LightTexture.pack(Math.max(9, LightTexture.block(luz)), LightTexture.sky(luz)), s.getId());
                }
                case FAROL -> {
                    if (t >= dev.beasts.entity.Escena.AVISO) {
                        pose.translate(0, s.altura(parcial), 0);
                        pose.mulPose(Axis.ZP.rotationDegrees((t - dev.beasts.entity.Escena.AVISO) * 9));
                        pose.translate(-0.5, 0, -0.5);
                        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(net.minecraft.world.level.block.Blocks.SOUL_LANTERN.defaultBlockState(), pose, buffer, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
                    }
                }
            }
            pose.popPose();
        }

        @Override
        protected float getShadowRadius(dev.beasts.entity.Escena s) {
            return switch (s.tipo()) {
                case RAMA, FAROL -> (float) s.radio() * Mth.clamp(s.edad(0) / dev.beasts.entity.Escena.AVISO, 0.15F, 1);
                case CURA, BOMBA -> 0.8F;
                case CORAZON, BROTE -> 0;
            };
        }

        @Override
        public ResourceLocation getTextureLocation(dev.beasts.entity.Escena s) {
            return TextureAtlas.LOCATION_BLOCKS;
        }
    }

    /** Flor tumbada en el suelo, mirando al techo, con su columna de luz. */
    static class DeFlor extends EntityRenderer<Flor> {
        DeFlor(EntityRendererProvider.Context c) {
            super(c);
        }

        @Override
        public void render(Flor f, float yaw, float parcial, PoseStack pose, MultiBufferSource buffer, int luz) {
            if (f.tickCount < 1 || f.tapada()) return;
            float e = f.abierta(parcial) * 1.25F, rayo = f.rayo(parcial);
            pose.pushPose();
            pose.translate(0, 0.3, 0);
            pose.mulPose(Axis.YP.rotationDegrees(f.vuelta(parcial)));
            pose.mulPose(Axis.XP.rotationDegrees(90));
            pose.scale(e, e, e);
            objeto(new ItemStack(Objetos.FLOR.get()), pose, buffer, LightTexture.FULL_BRIGHT, f.getId());
            pose.popPose();
            if (rayo <= 0 || f.techo() < 1) return;
            float alto = f.techo() - 0.4F;
            int bloques = Math.max(1, Mth.ceil(alto));
            pose.pushPose();
            pose.translate(-0.5, 0.4, -0.5);
            pose.scale(1, alto / bloques, 1);
            BeaconRenderer.renderBeaconBeam(pose, buffer, BeaconRenderer.BEAM_LOCATION, parcial, 1, f.level().getGameTime(), 0, bloques, rayo < 0.5F ? 0xFF8CFFE0 : 0xFFFFE9F5, 0.2F * rayo, 0.3F * rayo);
            if (rayo >= 0.5F) {
                float t = f.tickCount + parcial;
                funda(pose, buffer, bloques, 0.36F * rayo, t * 0.09F, t * 0.06F, 0xA0FF6FC0);
                funda(pose, buffer, bloques, 0.6F * rayo, -t * 0.05F, t * 0.03F, 0x487CFFDC);
            }
            pose.popPose();
        }

        /** Prisma translúcido que gira alrededor del núcleo. */
        private static void funda(PoseStack pose, MultiBufferSource buffer, float alto, float radio, float giro, float sube, int color) {
            var tela = buffer.getBuffer(RenderType.beaconBeam(BeaconRenderer.BEAM_LOCATION, true));
            var m = pose.last();
            for (int i = 0; i < 4; i++) for (int cara = 0; cara < 2; cara++) {
                float a = giro + (i + cara) * Mth.HALF_PI, b = giro + (i + 1 - cara) * Mth.HALF_PI;
                float[][] v = {{a, 0, 0}, {a, alto, 0}, {b, alto, 1}, {b, 0, 1}};
                for (float[] p : v) tela.addVertex(m, 0.5F + Mth.cos(p[0]) * radio * 1.414F, p[1], 0.5F + Mth.sin(p[0]) * radio * 1.414F).setColor(color)
                        .setUv(p[2], p[1] * 0.5F - sube).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(m, 0, 1, 0);
            }
        }

        @Override
        public ResourceLocation getTextureLocation(Flor f) {
            return TextureAtlas.LOCATION_BLOCKS;
        }
    }

    /** Partícula luminosa que gira, frena y se encoge al acabar. */
    static class Mota extends TextureSheetParticle {
        private final float giro;
        private final float tamano;

        Mota(ClientLevel nivel, double x, double y, double z, double vx, double vy, double vz, SpriteSet dibujo, float tamano, int vida, float gravedad) {
            super(nivel, x, y, z);
            xd = vx;
            yd = vy;
            zd = vz;
            friction = 0.9F;
            gravity = gravedad;
            hasPhysics = false;
            this.tamano = quadSize = tamano * (0.7F + random.nextFloat() * 0.6F);
            lifetime = vida / 2 + random.nextInt(vida);
            giro = (random.nextFloat() - 0.5F) * 0.35F;
            roll = oRoll = random.nextFloat() * 6.28F;
            pickSprite(dibujo);
        }

        @Override
        public void tick() {
            super.tick();
            oRoll = roll;
            roll += giro;
        }

        @Override
        public float getQuadSize(float parcial) {
            float v = (age + parcial) / lifetime;
            return tamano * Mth.clamp(Math.min(v * 6, (1 - v) * 2.5F), 0, 1);
        }

        @Override
        protected int getLightColor(float parcial) {
            return LightTexture.FULL_BRIGHT;
        }

        @Override
        public ParticleRenderType getRenderType() {
            return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
        }
    }

    static ParticleProvider<SimpleParticleType> mota(SpriteSet dibujo, float tamano, int vida, float gravedad) {
        return (tipo, nivel, x, y, z, vx, vy, vz) -> new Mota(nivel, x, y, z, vx, vy, vz, dibujo, tamano, vida, gravedad);
    }
}
