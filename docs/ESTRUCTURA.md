# Estructura del repo

```
.github/README.md       Portada del repo
docs/                   Documentación
gradle/, gradlew*       Gradle
build.gradle            Compilación y perfiles de ejecución
gradle.properties       Versiones y datos del mod
src/main/java/          Código
src/main/resources/     Recursos del juego
src/main/templates/     neoforge.mods.toml, se rellena al compilar
```

`src/dev/` (pruebas y rodaje) no se sube al repo y nunca entra en el jar.

## Código

Todo cuelga de `src/main/java/dev/beasts/`.

### Arranque y red

| Clase | Qué hace |
|---|---|
| `Beasts.java` | Entrada del mod: registra entidades, sonidos y eventos |
| `red/Red.java` | Mensajes entre cliente y servidor, y sesiones de la mesa de afilado |

### `entity/`: criaturas y combate

| Clase | Qué hace |
|---|---|
| `BestiaEntity` | Base común de las bestias |
| `Ataque` | Un ataque: animación, duración e impacto |
| `CazarGoal` | Persigue y elige con qué atacar |
| `OgroEntity` | Rey Ogro |
| `ReyHada` | Rey Renacido, la segunda fase |
| `DragonEntity` | Dragón |
| `Habitante` | Los vecinos del árbol |
| `HadaArraigada` | Hadas fundidas con los árboles |
| `Proyectil`, `FlechaDienteEntity` | Lo que se lanza |
| `Raiz`, `Flor`, `Escena` | Peligros y efectos de la arena |
| `Personaje`, `Bell`, `Reina` | Personajes de la historia |
| `Guion` | Diálogos de Bell. Es generado: no editar a mano |

### `mundo/`: bosque, árbol y progreso

| Clase | Qué hace |
|---|---|
| `BosqueMuerto` | Dónde está cada bosque |
| `Arboleda` | Planta el bosque: suelo, árboles, casas y estatuas |
| `Plano` | El Árbol del Rey Ogro, bloque a bloque |
| `ArbolEstructura`, `ArbolPieza` | Eligen el sitio y copian el plano al mundo |
| `Raices` | Raíces que salen de la aldea |
| `Fragua` | Cobertizo con la mesa de afilado |
| `Camara` | Cámara de la Reina |
| `Salon` | La arena viva: etapas de la pelea y cómo se deshacen |
| `Renacer`, `Brota` | El bosque que revive, y en qué se convierte cada bloque |
| `Bosque`, `Ceniza` | Bloques cerúleos y bloques del Bosque Muerto |
| `Cuento`, `Cronica` | Cuándo salen las escenas y qué lleva vivido cada jugador |

### `item/`: objetos

| Clase | Qué hace |
|---|---|
| `Objetos` | Registro de objetos |
| `MesaAfilado` | Bloque de la mesa de afilado |
| `Armadura`, `Salto` | Armadura de Raigambre y su salto |
| `CronicaItem` | El libro de la crónica |
| `FlechaDienteItem` | Flecha de diente de ogro |

### `client/`: lo que se ve y se oye

| Clase | Qué hace |
|---|---|
| `BeastsClient`, `Teclas` | Entrada del cliente y controles |
| `BestiaRenderer`, `PersonajeRenderer`, `HadaArraigadaRenderer`, `ArmaduraRenderer`, `FlechaRenderer`, `ArbolRenderers` | Dibujo de criaturas, armadura, proyectiles y partículas |
| `Vivo`, `Porte` | Movimiento de los personajes y del jugador con armadura |
| `Brillo`, `CieloMuerto` | Brillo dorado y cielo del Bosque Muerto |
| `Cinematica`, `EscenaBell` | Cinemáticas de la pelea y escenas de la historia |
| `PantallaAfilado`, `JuegosUtiles`, `Obra` | Minijuegos de afilado y su animación |
| `PantallaCronica`, `AvisoPagina` | Pantalla del libro y aviso de página nueva |
| `MusicaBosque`, `MusicaJefe`, `Silencio` | Música |

### `mixin/`: cambios al propio juego

| Clase | Qué hace |
|---|---|
| `BiomeSourceMixin`, `MultiNoiseBiomeSourceMixin`, `ChunkGeneratorMixin` | Ponen los bosques en la generación del mundo |
| `LevelMixin`, `LevelRendererMixin` | Cielo cubierto sin lluvia |
| `ItemRendererMixin`, `RenderTypeMixin` | Brillo dorado |
| `PlayerModelMixin` | Postura con la armadura |

## Recursos

En `src/main/resources/`:

| Carpeta | Contenido |
|---|---|
| `assets/beasts/geo`, `animations` | Modelos y animaciones de GeckoLib |
| `assets/beasts/models`, `blockstates` | Modelos de bloques y objetos |
| `assets/beasts/textures` | Texturas, por tipo |
| `assets/beasts/sounds`, `sounds.json` | Sonidos, música y voces |
| `assets/beasts/bell` | Figuras y labios de las escenas de la historia |
| `assets/beasts/lang` | Textos |
| `assets/beasts/particles` | Partículas |
| `data/beasts/worldgen` | Biomas, estructuras y vegetación |
| `data/beasts/recipe`, `loot_table`, `advancement` | Recetas, botines y avances |
| `data/beasts/damage_type`, `tags` | Tipos de daño y etiquetas propias |
| `data/minecraft`, `data/c` | Etiquetas del juego y compartidas entre mods |
| `beasts.mixins.json` | Lista de mixins |

Los nombres de estas carpetas los exigen Minecraft y GeckoLib, salvo `bell`, que la lee el código. No conviene moverlas.

## Dónde tocar

| Para cambiar... | Mira en |
|---|---|
| Un ataque o la vida de un jefe | `entity/OgroEntity`, `entity/ReyHada` |
| La arena durante la pelea | `mundo/Salon` |
| La forma del árbol | `mundo/Plano` |
| Cada cuánto aparece el árbol | `data/beasts/worldgen/structure_set` |
| Los minijuegos | `client/PantallaAfilado`, `client/JuegosUtiles` |
| Recetas o botines | `data/beasts/recipe`, `data/beasts/loot_table` |
| Textos | `assets/beasts/lang` |
