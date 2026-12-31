package dev.beasts.entity;

/** Un ataque: nombre de la animación, duración y momento del impacto (en ticks). */
public record Ataque(String animacion, int duracion, int impacto) {
}
