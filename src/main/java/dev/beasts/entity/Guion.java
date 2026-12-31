package dev.beasts.entity;

/** Generado por herramientas/voz_bell.py: qué dice Bell, con qué grabación, cuándo (ticks), con qué gesto y qué dibuja en el aire. No editar a mano. */
public final class Guion {
    public record Linea(String clave, String voz, int ini, int habla, String gesto, String figura, boolean reina) {
    }

    private Guion() {
    }

    public static final Linea[] ENCUENTRO = {
            new Linea("lejos", "stay_back", 0, 79, "asoma", null, false),
            new Linea("colmillos", "tusks", 97, 79, "acerca", null, false),
            new Linea("nombre", "name", 190, 119, "saluda", null, false),
            new Linea("casa", "home", 327, 67, "dibuja", "arbol", false),
            new Linea("cartas", "letters", 412, 118, "habla", "hada", false),
            new Linea("tarde", "too_late", 546, 138, "llora", "ceniza", false),
            new Linea("pastor", "shepherd", 712, 118, "cuenta", "cielo", false),
            new Linea("barquera", "ferrywoman", 842, 64, "dibuja", "rio", false),
            new Linea("huellas", "footprints", 918, 108, "senala", "huellas", false),
            new Linea("ogros", "ogres", 1046, 106, "rabia", "ogro", false),
            new Linea("todos", "everyone", 1166, 77, "niega", "ogro", false),
            new Linea("cancion", "song", 1261, 82, "llora", "cancion", false),
            new Linea("arboles", "trees", 1363, 103, "anora", "arraigada", false),
            new Linea("espera", "waiting", 1488, 99, "suplica", null, false),
            new Linea("rey", "their_king", 1601, 94, "dibuja", "corona", false),
            new Linea("cerca", "nearby", 1715, 58, "adios", null, false)};
    public static final int DURA_ENCUENTRO = 1805;

    public static final Linea[] REINA = {
            new Linea("puerta", "door", 0, 116, "mira", null, true),
            new Linea("viva", "alive", 136, 85, "sorpresa", null, false),
            new Linea("llegaste", "not_late", 235, 80, "tiende", null, true),
            new Linea("escondi", "hidden", 339, 103, "habla", "raices", true),
            new Linea("salir", "leaving", 458, 48, "duele", "raices", true),
            new Linea("culpa", "blame", 530, 92, "niega", "ogro", false),
            new Linea("nosotros", "our_people", 638, 110, "habla", "ogro", true),
            new Linea("piel", "skin", 772, 71, "habla", "hada", true),
            new Linea("vulkorath", "vulkorath", 869, 103, "duele", "dragon", true),
            new Linea("oido", "rumour", 998, 103, "habla", "montana", false),
            new Linea("raro", "strange", 1117, 155, "duda", "dragon", false),
            new Linea("ojos", "eyes", 1290, 94, "mira", "ojos", true),
            new Linea("gracias", "thanks", 1410, 77, "tiende", "corona", true),
            new Linea("ire", "i_will_go", 1507, 93, "adios", null, false)};
    public static final int DURA_REINA = 1636;
}
