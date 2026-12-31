package dev.beasts.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import dev.beasts.Beasts;
import dev.beasts.item.Objetos;
import dev.beasts.mundo.Bosque;
import dev.beasts.mundo.Cronica;
import dev.beasts.red.Red;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/** El libro abierto: a la izquierda la lámina, a la derecha lo que pasó. La última doble página dice qué hacer ahora y hacia dónde queda. */
public class PantallaCronica extends Screen {
    private static final int ANCHO = 336, ALTO = 214, MEDIO = ANCHO / 2, CAJA = 134, LW = 134, LH = 112, LX = 18, LY = 22, TX = MEDIO + 15;
    private static final int TINTA = 0x3A2414, ROJO = 0x8A3A22, TENUE = 0x8C7355;
    private static final ResourceLocation LIBRO = Beasts.id("textures/gui/chronicle.png"), ROSA = Beasts.id("textures/gui/chronicle_compass.png");
    /** Lo que tarda una página nueva en dibujarse y escribirse, y una hoja en pasar. */
    private static final float DIBUJA = 70, COLOREA = 60, PASA = 9, LETRAS = 2.2F;
    private static final String[] ROMANOS = {"I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X", "XI"};

    private final List<Integer> paginas = new ArrayList<>();
    private final int paso;
    private final Red.Libro datos;
    /** Las que aún no se han visto escribirse. */
    private int nuevas;
    private int hoja, hojaAntes, tick, desde, pasaDesde = -99;
    private float escala, ox, oy;
    private int sobre = -1;

    private PantallaCronica(Red.Libro m) {
        super(Component.translatable("item.beasts.chronicle"));
        datos = m;
        for (int i = 0; i < Cronica.CAPITULOS; i++) if ((m.vivido() & 1 << i) != 0) paginas.add(i);
        paso = Cronica.siguiente(m.vivido());
        nuevas = m.vivido() & ~m.leido();
        hoja = paginas.size();
        for (int i = paginas.size() - 1; i >= 0; i--) if ((nuevas & 1 << paginas.get(i)) != 0) hoja = i;
        hojaAntes = hoja;
    }

    public static void abrir(Red.Libro m) {
        var mc = Minecraft.getInstance();
        mc.setScreen(new PantallaCronica(m));
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 0.8F, 1F));
    }

    @Override
    protected void init() {
        escala = Math.min(1, Math.min(width / (ANCHO + 30F), height / (ALTO + 6F)));
        ox = (width - ANCHO * escala) / 2;
        oy = (height - ALTO * escala) / 2;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void tick() {
        tick++;
        if (escribiendo() && tick - desde < DIBUJA && (tick - desde) % 9 == 3) minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BRUSH_GENERIC, 1.5F + (tick % 5) * 0.06F, 0.22F));
        if (escribiendo() && edad(0) > Math.max(DIBUJA + COLOREA, texto(paginas.get(hoja)).length() / LETRAS + 30)) nuevas &= ~(1 << paginas.get(hoja));
    }

    private boolean escribiendo() {
        return hoja < paginas.size() && (nuevas & 1 << paginas.get(hoja)) != 0;
    }

    private float edad(float parcial) {
        return tick + parcial - desde;
    }

    private static String texto(int c) {
        return Component.translatable("chronicle.beasts." + c + ".text").getString();
    }

    // ---------- pasar hojas ----------

    public void ir(int a) {
        a = Mth.clamp(a, 0, paginas.size());
        if (a == hoja) return;
        if (escribiendo()) nuevas &= ~(1 << paginas.get(hoja));
        hojaAntes = hoja;
        hoja = a;
        pasaDesde = tick;
        desde = tick + (int) PASA;
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 0.95F + (tick % 3) * 0.05F, 1F));
    }

    @Override
    public boolean mouseClicked(double mx, double my, int b) {
        double x = (mx - ox) / escala, y = (my - oy) / escala;
        int l = lengueta(x, y);
        if (l >= 0) ir(l);
        else if (b == 1) ir(hoja - 1);
        else if (y > ALTO - 28 && x > ANCHO - 44 && x < ANCHO) ir(hoja + 1);
        else if (y > ALTO - 28 && x > 0 && x < 44) ir(hoja - 1);
        else if (escribiendo()) nuevas &= ~(1 << paginas.get(hoja));
        else return super.mouseClicked(mx, my, b);
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        ir(hoja + (dy < 0 ? 1 : -1));
        return true;
    }

    @Override
    public boolean keyPressed(int k, int s, int m) {
        if (k == GLFW.GLFW_KEY_RIGHT || k == GLFW.GLFW_KEY_D || k == GLFW.GLFW_KEY_PAGE_DOWN) ir(hoja + 1);
        else if (k == GLFW.GLFW_KEY_LEFT || k == GLFW.GLFW_KEY_A || k == GLFW.GLFW_KEY_PAGE_UP) ir(hoja - 1);
        else if (minecraft.options.keyInventory.matches(k, s)) onClose();
        else return super.keyPressed(k, s, m);
        return true;
    }

    private int lengueta(double x, double y) {
        if (x < ANCHO - 5 || x > ANCHO + 14) return -1;
        int i = (int) Math.floor((y - 14) / 15);
        return i >= 0 && i <= paginas.size() && (y - 14) % 15 < 14 ? i : -1;
    }

    // ---------- dibujar ----------

    @Override
    public void render(GuiGraphics g, int mx, int my, float parcial) {
        renderBackground(g, mx, my, parcial);
        double x = (mx - ox) / escala, y = (my - oy) / escala;
        sobre = lengueta(x, y);
        var p = g.pose();
        p.pushPose();
        p.translate(ox, oy, 0);
        p.scale(escala, escala, 1);
        for (int i = 0; i <= paginas.size(); i++) lengueta(g, i);
        float u = (tick + parcial - pasaDesde) / PASA;
        if (u >= 1) {
            lado(g, hoja, false, parcial);
            lado(g, hoja, true, parcial);
        } else {
            // la hoja que pasa se estrecha hasta el lomo y se abre al otro lado
            boolean ade = hoja > hojaAntes;
            u = u * u * (3 - 2 * u);
            lado(g, ade ? hojaAntes : hoja, false, parcial);
            lado(g, ade ? hoja : hojaAntes, true, parcial);
            boolean primera = u < 0.5F, derecha = ade == primera;
            float s = Math.max(0.01F, Mth.abs(Mth.cos(u * Mth.PI)));
            p.pushPose();
            p.translate(MEDIO, 0, 20);
            p.scale(s, 1, 1);
            p.translate(-MEDIO, 0, 0);
            lado(g, primera ? hojaAntes : hoja, derecha, parcial);
            int oscuro = (int) (90 * (1 - s)) << 24;
            g.fill(derecha ? MEDIO : 8, 7, derecha ? ANCHO - 8 : MEDIO, ALTO - 9, 200, oscuro);
            p.popPose();
        }
        if (sobre >= 0) {
            p.translate(0, 0, 300);
            Component n = sobre == paginas.size() ? Component.translatable("chronicle.beasts.next") : Component.translatable("chronicle.beasts." + paginas.get(sobre) + ".title");
            int w = font.width(n), yy = 14 + sobre * 15;
            g.fill(ANCHO - 14 - w, yy, ANCHO - 6, yy + 13, 0xEE2A1A10);
            g.drawString(font, n, ANCHO - 10 - w, yy + 3, 0xF2DFB4, false);
        }
        p.popPose();
    }

    private void lengueta(GuiGraphics g, int i) {
        boolean yo = i == hoja, ahora = i == paginas.size(), nueva = !ahora && (nuevas & 1 << paginas.get(i)) != 0;
        int y = 14 + i * 15, x1 = ANCHO + (yo ? 13 : sobre == i ? 11 : 8), c = ahora ? 0xFFA8442C : nueva ? 0xFF3E9C80 : 0xFF6A4526;
        g.fill(ANCHO - 12, y, x1, y + 13, 0xFF24140C);
        g.fill(ANCHO - 12, y + 1, x1 - 1, y + 12, c);
        g.fill(ANCHO - 12, y + 1, x1 - 1, y + 2, 0x40FFFFFF);
    }

    /** Media página doble, con su papel debajo. */
    private void lado(GuiGraphics g, int cual, boolean derecha, float parcial) {
        int x = derecha ? MEDIO : 0;
        g.blit(LIBRO, x, 0, MEDIO, ALTO, derecha ? ANCHO : 0, 0, ANCHO, ALTO * 2, ANCHO * 2, ALTO * 2);
        boolean ultima = cual >= paginas.size();
        float t = cual == hoja && !ultima && (nuevas & 1 << paginas.get(cual)) != 0 ? Math.max(0, edad(parcial)) : 9999;
        if (!derecha) {
            if (ultima) boceto(g);
            else lamina(g, paginas.get(cual), t);
            if (cual > 0) g.drawString(font, "<", 20, ALTO - 24, TENUE, false);
        } else {
            if (ultima) siguiente(g, parcial);
            else capitulo(g, paginas.get(cual), t);
            if (cual < paginas.size()) g.drawString(font, ">", ANCHO - 25, ALTO - 24, TENUE, false);
        }
        g.flush();
    }

    private static ResourceLocation imagen(int c, boolean tinta) {
        return Beasts.id("textures/gui/chronicle/" + c + (tinta ? "_ink" : "") + ".png");
    }

    /** Primero la pluma recorre la lámina; después el color cala desde el centro. */
    private void lamina(GuiGraphics g, int c, float t) {
        RenderSystem.enableBlend();
        if (t >= DIBUJA + COLOREA) g.blit(imagen(c, false), LX, LY, LW, LH, 0, 0, LW, LH, LW, LH);
        else {
            float u = t / DIBUJA;
            for (int i = 0; i < LW; i += 2) {
                float a = Mth.clamp((u * 1.25F - i / (float) LW) * 6 + Mth.sin(i * 1.7F) * 0.35F, 0, 1);
                if (a <= 0) continue;
                g.setColor(1, 1, 1, a);
                g.blit(imagen(c, true), LX + i, LY, 2, LH, i, 0, 2, LH, LW, LH);
            }
            float v = (t - DIBUJA) / COLOREA;
            if (v > 0) for (int i = 0; i < LW; i += 6) for (int k = 0; k < LH; k += 6) {
                int w = Math.min(6, LW - i), h = Math.min(6, LH - k);
                float d = (float) Math.hypot((i - LW / 2F) / LW, (k - LH / 2F) / LH) + ((i * 31 + k * 17) % 23) / 110F;
                float a = Mth.clamp((v * 1.35F - d) * 4, 0, 1);
                if (a <= 0) continue;
                g.setColor(1, 1, 1, a);
                g.blit(imagen(c, false), LX + i, LY + k, w, h, i, k, w, h, LW, LH);
            }
            g.setColor(1, 1, 1, 1);
        }
        RenderSystem.disableBlend();
        Component pie = Component.translatable("chronicle.beasts." + c + ".caption");
        int y = LY + LH + 9;
        for (var l : font.split(pie.copy().withStyle(s -> s.withItalic(true)), CAJA)) {
            int a = (int) (Mth.clamp((t - DIBUJA) / 20, 0, 1) * 255);
            if (a > 8) g.drawString(font, l, LX + (LW - font.width(l)) / 2, y, a << 24 | TENUE, false);
            y += 10;
        }
        centrado(g, ROMANOS[c], LX + LW / 2, 10, ROJO);
    }

    private void centrado(GuiGraphics g, String s, int x, int y, int color) {
        g.drawString(font, s, x - font.width(s) / 2, y, color, false);
    }

    private int titulo(GuiGraphics g, Component t, int y, int color) {
        for (var l : font.split(t, CAJA)) {
            g.drawString(font, l, TX, y, color, false);
            y += 11;
        }
        g.fill(TX, y + 1, TX + CAJA, y + 2, 0x60000000 | ROJO);
        g.fill(TX + CAJA / 2 - 2, y, TX + CAJA / 2 + 2, y + 3, 0xFF000000 | ROJO);
        return y + 9;
    }

    private void capitulo(GuiGraphics g, int c, float t) {
        int y = titulo(g, Component.translatable("chronicle.beasts." + c + ".title"), 15, ROJO), quedan = (int) Math.min(99999, t * LETRAS);
        for (FormattedText l : font.getSplitter().splitLines(texto(c), CAJA, Style.EMPTY)) {
            String s = l.getString();
            if (quedan <= 0) return;
            g.drawString(font, s.length() > quedan ? s.substring(0, quedan) : s, TX, y, TINTA, false);
            quedan -= s.length();
            y += s.isBlank() ? 6 : 10;
        }
    }

    // ---------- lo que viene ----------

    /** La lámina que aún no ha pasado: solo unas líneas de tinta sin terminar. */
    private void boceto(GuiGraphics g) {
        RenderSystem.enableBlend();
        for (int i = 0; i < LW; i += 2) {
            g.setColor(1, 1, 1, 0.42F * Mth.clamp(1.25F - i / (float) LW, 0, 1));
            g.blit(imagen(paso >= Cronica.CAPITULOS ? Cronica.FUEGO : paso, true), LX + i, LY, 2, LH, i, 0, 2, LH, LW, LH);
        }
        g.setColor(1, 1, 1, 1);
        RenderSystem.disableBlend();
        centrado(g, paso < ROMANOS.length ? ROMANOS[paso] : "...", LX + LW / 2, 10, TENUE);
        int y = LY + LH + 9;
        for (var l : font.split(Component.translatable("chronicle.beasts.unwritten").withStyle(s -> s.withItalic(true)), CAJA)) {
            g.drawString(font, l, LX + (LW - font.width(l)) / 2, y, TENUE, false);
            y += 10;
        }
    }

    private static List<ItemStack> hacenFalta(int paso) {
        var filo = Objetos.AFILADAS.get("diamond").get().getDefaultInstance();
        return switch (paso) {
            case Cronica.FILO -> List.of(new ItemStack(Items.NETHERITE_INGOT), new ItemStack(Items.SMOOTH_STONE, 3), new ItemStack(Items.OAK_PLANKS, 2), Objetos.MESA_AFILADO.get().getDefaultInstance(), filo);
            case Cronica.TRONO, Cronica.DENTRO, Cronica.VIVE -> List.of(filo, new ItemStack(Items.SHIELD), new ItemStack(Items.GOLDEN_APPLE));
            case Cronica.METAL -> List.of(Objetos.UTILES.get("iron_axe").get().getDefaultInstance(), Objetos.UTILES.get("iron_pickaxe").get().getDefaultInstance(), new ItemStack(Bosque.MINERAL.get()), Objetos.RAIGAMBRE_BRUTO.get().getDefaultInstance());
            case Cronica.ALAS -> List.of(Objetos.MEMBRANA.get().getDefaultInstance(), Objetos.LINGOTE.get().getDefaultInstance(), Objetos.PETO.get().getDefaultInstance(), new ItemStack(Items.SMITHING_TABLE), Objetos.PETO_ALADO.get().getDefaultInstance());
            default -> List.of();
        };
    }

    private void siguiente(GuiGraphics g, float parcial) {
        g.drawString(font, Component.translatable("chronicle.beasts.next"), TX, 13, TENUE, false);
        int y = titulo(g, Component.translatable("chronicle.beasts.step." + paso + ".title"), 25, ROJO);
        for (var l : font.split(Component.translatable("chronicle.beasts.step." + paso + ".text"), CAJA)) {
            g.drawString(font, l, TX, y, TINTA, false);
            y += 10;
        }
        var cosas = hacenFalta(paso);
        if (!cosas.isEmpty()) {
            y += 3;
            for (int i = 0; i < cosas.size(); i++) {
                int x = TX + i * 22;
                g.fill(x, y, x + 18, y + 18, 0x28000000 | TINTA);
                g.renderFakeItem(cosas.get(i), x + 1, y + 1);
                if (cosas.get(i).getCount() > 1) g.renderItemDecorations(font, cosas.get(i), x + 1, y + 1);
            }
        }
        brujula(g, parcial);
    }

    /** Arriba en la rosa es hacia donde se está mirando. */
    private void brujula(GuiGraphics g, float parcial) {
        int cy = ALTO - 38;
        if (!datos.superficie()) {
            int y = cy - 6;
            for (var l : font.split(Component.translatable("chronicle.beasts.other_world"), CAJA)) {
                g.drawString(font, l, TX, y, ROJO, false);
                y += 10;
            }
            return;
        }
        if (datos.meta().isEmpty() || minecraft.player == null) return;
        BlockPos m = datos.meta().get();
        var j = minecraft.player;
        double dx = m.getX() + 0.5 - j.getX(), dz = m.getZ() + 0.5 - j.getZ(), dy = m.getY() - j.getY();
        int lejos = (int) Math.round(Math.hypot(dx, dz));
        float giro = (float) Math.toDegrees(Math.atan2(-dx, dz)), rel = Mth.wrapDegrees(giro - j.getYRot());
        int cx = TX + 19;
        RenderSystem.enableBlend();
        g.blit(ROSA, cx - 19, cy - 19, 38, 38, 0, 0, 76, 76, 152, 76);
        var p = g.pose();
        p.pushPose();
        p.translate(cx, cy, 1);
        p.mulPose(Axis.ZP.rotationDegrees(rel + Mth.sin((tick + parcial) * 0.16F) * 2.5F));
        g.blit(ROSA, -19, -19, 38, 38, 76, 0, 76, 76, 152, 76);
        p.popPose();
        RenderSystem.disableBlend();
        int x = TX + 44;
        if (lejos < 6 && Math.abs(dy) < 6) {
            g.drawString(font, Component.translatable("chronicle.beasts.here"), x, cy - 4, TINTA, false);
            return;
        }
        String[] r = {"south", "southwest", "west", "northwest", "north", "northeast", "east", "southeast"};
        g.drawString(font, Component.translatable("chronicle.beasts.distance", lejos), x, cy - 14, TINTA, false);
        g.drawString(font, Component.translatable("chronicle.beasts.dir." + r[Math.floorMod(Math.round(giro / 45F), 8)]), x, cy - 4, TINTA, false);
        if (lejos < 60 && Math.abs(dy) >= 6) g.drawString(font, Component.translatable(dy > 0 ? "chronicle.beasts.up" : "chronicle.beasts.down", (int) Math.abs(dy)), x, cy + 6, ROJO, false);
    }
}
