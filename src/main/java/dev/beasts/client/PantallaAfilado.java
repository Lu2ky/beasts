package dev.beasts.client;

import dev.beasts.red.Red;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/** Tres minijuegos seguidos. Espada: muela (ritmo), ángulo (pulso) y mellas (puntería). Hacha y pico tienen los suyos en JuegosUtiles. */
public class PantallaAfilado extends Screen {
    private static final int ANCHO = 260, ALTO = 150;
    private final BlockPos mesa;
    private final int dificultad;
    private final ItemStack espada;
    private final RandomSource azar = RandomSource.create();
    /** Juega solo: para las pruebas. */
    static boolean auto;
    private final int tipo;
    private JuegosUtiles util;

    private int fase = 1;
    private boolean jugando;
    private boolean pulsado;
    private int t;
    private int total;
    private int puntos = -1;
    private boolean fallada;
    /** Solo en la prueba automática: fallar a propósito. */
    public static boolean autoFallar;
    private final Obra obra;

    // muela
    private float marca, marcaAntes, sentido = 1, zona;
    private int intentos, suma;
    // ángulo
    private float aguja = 0.2F, agujaAntes = 0.2F, velocidad, objetivo = 0.5F, objetivoAntes = 0.5F;
    private int dentro;
    // mellas
    private int mella, aciertos, vida;
    private float mellaX, mellaY;

    private PantallaAfilado(BlockPos mesa, int dificultad) {
        super(Component.translatable("afilado.beasts.titulo"));
        this.mesa = mesa;
        this.dificultad = dificultad;
        this.espada = Minecraft.getInstance().player.getMainHandItem().copy();
        this.tipo = dev.beasts.item.Objetos.tipo(espada);
        this.obra = new Obra(espada, mesa);
    }

    public static void abrir(BlockPos mesa, int dificultad) {
        Minecraft.getInstance().setScreen(new PantallaAfilado(mesa, dificultad));
    }

    public int fase() {
        return puntos >= 0 ? 4 : fase;
    }

    public Obra obra() {
        return obra;
    }

    public boolean jugando() {
        return jugando;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float parcial) {
        if (!obra.ocupado()) super.renderBackground(g, mx, my, parcial);
    }

    @Override
    public void removed() {
        obra.cerrar();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private float anchoZona() {
        return 0.24F - 0.022F * dificultad;
    }

    private void sonar(SoundEvent s, float tono) {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(s, tono, 0.6F));
    }

    private void empezarFase() {
        jugando = true;
        if (fase == 1) PacketDistributor.sendToServer(new Red.Resultado(mesa, Red.EMPIEZA));
        t = 0;
        if (tipo > 0) util = new JuegosUtiles(tipo * 3 + fase, dificultad, espada, this::sonar);
        zona = 0.2F + azar.nextFloat() * 0.6F;
        nuevaMella();
    }

    private void nuevaMella() {
        mellaX = 0.05F + azar.nextFloat() * 0.9F;
        mellaY = azar.nextBoolean() ? -1 : 1;
        vida = 34 - dificultad * 2;
    }

    private void acabarFase(int nota) {
        total += nota;
        jugando = false;
        pulsado = false;
        obra.empezar(fase - 1, nota >= Red.APROBADO);
        t = 0;
        if (nota < Red.APROBADO) {
            puntos = nota;
            fallada = true;
            PacketDistributor.sendToServer(new Red.Resultado(mesa, Red.FALLO));
        } else if (fase < 3) {
            fase++;
        } else {
            puntos = total / 3;
            PacketDistributor.sendToServer(new Red.Resultado(mesa, puntos));
        }
    }

    @Override
    public void tick() {
        t++;
        marcaAntes = marca;
        agujaAntes = aguja;
        objetivoAntes = objetivo;
        obra.tick();
        if (obra.ocupado()) {
            t = 0;
            return;
        }
        // Al terminar, la espada queda entera: nueva si se aprobó, la de antes si no.
        if (puntos >= 0) {
                        if (t > 100) onClose();
            return;
        }
        if (auto) jugarSolo();
        if (!jugando) return;
        if (tipo > 0) {
            util.tick();
            if (util.nota >= 0) acabarFase(util.nota);
            return;
        }
        if (fase == 1) {
            marca += sentido * (0.035F + 0.005F * dificultad);
            if (marca >= 1 || marca <= 0) {
                marca = Mth.clamp(marca, 0, 1);
                sentido = -sentido;
            }
        } else if (fase == 2) {
            velocidad = Mth.clamp(velocidad + (pulsado ? 0.007F : -0.007F), -0.04F, 0.04F);
            aguja += velocidad;
            if (aguja <= 0 || aguja >= 1) {
                aguja = Mth.clamp(aguja, 0, 1);
                velocidad = 0;
            }
            float r = t * (0.035F + 0.004F * dificultad);
            objetivo = 0.5F + 0.3F * Mth.sin(r) * Mth.cos(r * 0.37F);
            if (Math.abs(aguja - objetivo) <= anchoZona() / 2 + 0.02F) dentro++;
            if (t >= 160) acabarFase(Math.min(100, dentro * 135 / 160));
        } else {
            if (--vida <= 0) siguienteMella();
        }
    }

    private void siguienteMella() {
        if (++mella >= 12) acabarFase(aciertos * 100 / 12);
        else nuevaMella();
    }

    private void golpeMuela() {
        float lejos = Math.abs(marca - zona) / (anchoZona() / 2);
        if (lejos <= 1) {
            suma += (int) (100 - 35 * lejos);
            sonar(SoundEvents.GRINDSTONE_USE, 1.2F);
        } else {
            sonar(SoundEvents.ANVIL_LAND, 1.6F);
        }
        zona = 0.15F + azar.nextFloat() * 0.7F;
        if (++intentos >= 5) acabarFase(suma / 5);
    }

    private int barraX() {
        return width / 2 - 100;
    }

    private int centroY() {
        return height / 2 + 10;
    }

    private void clicMella(double x, double y) {
        double mx = barraX() + mellaX * 200, my = centroY() + mellaY * 7;
        if (Math.hypot(x - mx, y - my) <= 9) {
            aciertos++;
            sonar(SoundEvents.ANVIL_USE, 1.8F);
            siguienteMella();
        }
    }

    private void pulsar() {
        if (obra.ocupado()) return;
        if (puntos >= 0) {
            onClose();
            return;
        }
        if (!jugando) {
            empezarFase();
            return;
        }
        pulsado = true;
        if (fase == 1) golpeMuela();
    }

    @Override
    public void mouseMoved(double x, double y) {
        if (jugando && tipo > 0 && !auto) util.raton(x - width / 2.0, y - centroY());
    }

    @Override
    public boolean mouseDragged(double x, double y, int boton, double dx, double dy) {
        mouseMoved(x, y);
        return true;
    }

    @Override
    public boolean mouseClicked(double x, double y, int boton) {
        if (jugando && tipo > 0) {
            util.pulsa(boton == 1 ? 1 : -1);
            return true;
        }
        if (jugando && fase == 3) clicMella(x, y);
        else pulsar();
        return true;
    }

    @Override
    public boolean mouseReleased(double x, double y, int boton) {
        if (jugando && tipo > 0) util.suelta();
        pulsado = false;
        return true;
    }

    @Override
    public boolean keyPressed(int tecla, int codigo, int mods) {
        // 65 y 263: A y flecha izquierda; 68 y 262: D y flecha derecha
        if (jugando && tipo > 0 && (tecla == 32 || tecla == 65 || tecla == 263 || tecla == 68 || tecla == 262)) {
            if (!pulsado) util.pulsa(tecla == 68 || tecla == 262 ? 1 : -1);
            pulsado = true;
            return true;
        }
        if (tecla == 32) {
            if (!pulsado && !(jugando && fase == 3)) pulsar();
            return true;
        }
        return super.keyPressed(tecla, codigo, mods);
    }

    @Override
    public boolean keyReleased(int tecla, int codigo, int mods) {
        if (jugando && tipo > 0) {
            util.suelta();
            pulsado = false;
        }
        if (tecla == 32) pulsado = false;
        return super.keyReleased(tecla, codigo, mods);
    }

    // Solo en la prueba automática.
    private void jugarSolo() {
        if (puntos >= 0) return;
        if (!jugando) {
            if (t > 20) empezarFase();
        } else if (tipo > 0) {
            util.solo(autoFallar);
        } else if (fase == 1) {
            if (autoFallar) {
                if (t > 30 && t % 8 == 0 && Math.abs(marca - zona) > anchoZona()) golpeMuela();
                return;
            }
            if (t > 30 && t % 2 == 0 && Math.abs(marca - zona) < anchoZona() / 2) golpeMuela();
        } else if (fase == 2) {
            pulsado = aguja + velocidad * 4 < objetivo;
        } else if (vida < 20) {
            clicMella(barraX() + mellaX * 200, centroY() + mellaY * 7);
        }
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float parcial) {
        // Mientras el personaje trabaja no hay ventana: solo lo que está haciendo.
        if (obra.ocupado()) {
            int banda = height / 10;
            g.fill(0, 0, width, banda, 0xFF000000);
            g.fill(0, height - banda, width, height, 0xFF000000);
            g.drawCenteredString(font, obra.titulo(), width / 2, height - banda / 2 - 4, 0xFFD080);
            return;
        }
        super.render(g, mx, my, parcial);
        int x0 = width / 2 - ANCHO / 2, y0 = height / 2 - ALTO / 2;
        g.fill(x0 - 2, y0 - 2, x0 + ANCHO + 2, y0 + ALTO + 2, 0xFF2A1E14);
        g.fill(x0, y0, x0 + ANCHO, y0 + ALTO, 0xF0473422);
        g.fill(x0 + 6, y0 + 36, x0 + ANCHO - 6, y0 + ALTO - 6, 0xFF231A12);
        g.renderItem(espada, x0 + 8, y0 + 8);
        int cx = width / 2, cy = centroY();
        if (puntos >= 0) {
            boolean bien = !fallada;
            g.drawCenteredString(font, Component.translatable((bien ? "afilado.beasts.resultado_bien" : "afilado.beasts.resultado_mal") + tipo), cx, y0 + 9, bien ? 0x7CFF7C : 0xFF7060);
            g.drawCenteredString(font, Component.translatable("afilado.beasts.puntos", puntos), cx, y0 + 22, 0xFFFFFF);
            var pose = g.pose();
            pose.pushPose();
            pose.translate(cx, y0 + 82, 0);
            pose.scale(4, 4, 4);
            g.renderItem(minecraft.player.getMainHandItem(), -8, -8);
            if (!bien) g.renderItemDecorations(font, minecraft.player.getMainHandItem(), -8, -8);
            pose.popPose();
            if (!bien) g.drawCenteredString(font, Component.translatable("afilado.beasts.gastada"), cx, y0 + ALTO - 20, 0xD0B090);
            if (puntos >= Red.PERFECTO) g.drawCenteredString(font, Component.translatable("afilado.beasts.perfecto"), cx, y0 + ALTO - 20, 0x7FE8FF);
            return;
        }
        g.drawCenteredString(font, Component.translatable("afilado.beasts.juego" + (tipo * 3 + fase)), cx, y0 + 9, 0xFFD080);
        g.drawCenteredString(font, Component.translatable("afilado.beasts.fase", fase), cx, y0 + 22, 0xB0A090);
        if (!jugando) {
            int y = cy - 28;
            for (var linea : font.split(Component.translatable("afilado.beasts.ayuda" + (tipo * 3 + fase)), ANCHO - 30)) {
                g.drawCenteredString(font, linea, cx, y, 0xFFFFFF);
                y += 11;
            }
            g.drawCenteredString(font, Component.translatable("afilado.beasts.empezar"), cx, cy + 26, 0x90FF90);
            return;
        }
        if (tipo > 0) {
            var pose = g.pose();
            pose.pushPose();
            pose.translate(cx, cy, 0);
            util.dibuja(g, font, parcial);
            pose.popPose();
            return;
        }
        int bx = barraX();
        float medio = anchoZona() / 2;
        if (fase == 1) {
            muela(g, cx, cy - 22, (t + parcial) * 18);
            g.fill(bx, cy + 12, bx + 200, cy + 26, 0xFF55453A);
            g.fill(bx + (int) ((zona - medio) * 200), cy + 12, bx + (int) ((zona + medio) * 200), cy + 26, 0xFF3FAF4A);
            int m = bx + (int) (Mth.lerp(parcial, marcaAntes, marca) * 200);
            g.fill(m - 2, cy + 8, m + 2, cy + 30, 0xFFFFFFFF);
            g.drawCenteredString(font, intentos + " / 5", cx, cy + 40, 0xB0A090);
        } else if (fase == 2) {
            int arriba = cy - 34, alto = 92;
            float obj = Mth.lerp(parcial, objetivoAntes, objetivo), ag = Mth.lerp(parcial, agujaAntes, aguja);
            g.fill(cx - 14, arriba, cx + 14, arriba + alto, 0xFF55453A);
            g.fill(cx - 14, arriba + (int) ((1 - obj - medio) * alto), cx + 14, arriba + (int) ((1 - obj + medio) * alto), 0xFF3FAF4A);
            int ya = arriba + (int) ((1 - ag) * alto);
            g.fill(cx - 26, ya - 2, cx + 26, ya + 2, 0xFFFFFFFF);
            g.fill(bx, arriba + alto - (int) (alto * Math.min(1F, dentro * 135 / 16000F)), bx + 8, arriba + alto, 0xFF7FE8FF);
            g.fill(bx + 192, arriba + (int) (alto * t / 160F), bx + 200, arriba + alto, 0xFFC08040);
        } else {
            // la hoja vista de lado, con la mella brillando en uno de los filos
            g.fill(bx - 14, cy - 3, bx, cy + 3, 0xFF5A3A20);
            g.fill(bx, cy - 9, bx + 4, cy + 9, 0xFF8A8A90);
            g.fill(bx + 4, cy - 7, bx + 200, cy + 7, 0xFFB8BCC6);
            g.fill(bx + 4, cy - 1, bx + 190, cy + 1, 0xFF70747E);
            g.fill(bx + 200, cy - 4, bx + 206, cy + 4, 0xFFB8BCC6);
            int px = bx + (int) (mellaX * 200), py = cy + (int) (mellaY * 7);
            int radio = 2 + vida / 8;
            g.fill(px - radio, py - 1, px + radio, py + 1, 0xFFFF5030);
            g.fill(px - 1, py - radio, px + 1, py + radio, 0xFFFF5030);
            g.fill(px - 2, py - 2, px + 2, py + 2, 0xFFFFE070);
            g.drawCenteredString(font, aciertos + " / " + mella, cx, cy + 40, 0xB0A090);
        }
    }

    private void muela(GuiGraphics g, int cx, int cy, float giro) {
        var pose = g.pose();
        pose.pushPose();
        pose.translate(cx, cy, 0);
        pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(giro % 360));
        for (int i = 0; i < 4; i++) {
            pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(22.5F));
            g.fill(-15, -15, 15, 15, i % 2 == 0 ? 0xFF4C4048 : 0xFF5E5058);
        }
        g.fill(-3, -3, 3, 3, 0xFFC0C4CC);
        g.fill(6, -2, 12, 2, 0xFF8A7A84);
        pose.popPose();
    }
}
