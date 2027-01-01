# Diagramas UML

Hechos en Mermaid: GitHub los dibuja solo y se editan como texto. Si cambias el código, actualiza también el diagrama.

- [Clases](#clases)
- [Paquetes](#paquetes)
- [Secuencia del afilado](#secuencia-del-afilado)

## Clases

### Bestias

Todo lo que pelea hereda de `BestiaEntity`, que lleva el ataque en curso, la furia, el aturdimiento y la barra de vida. Cada bestia decide qué ataque usar (`elegirAtaque`) y qué hace al golpear (`impacto`).

```mermaid
classDiagram
    direction TB
    class Monster {
        <<Minecraft>>
    }
    class GeoEntity {
        <<interface, GeckoLib>>
    }
    class BestiaEntity {
        <<abstract>>
        #Ataque ataque
        #int tickAtaque
        #int espera
        -BlockPos casa
        -boolean furia
        +empezar(Ataque)
        +aturdir(int) boolean
        +alcance()* double
        +elegirAtaque(LivingEntity, double)* Ataque
        #impacto(Ataque, int)*
        #puedeHerir(DamageSource)* boolean
    }
    class Ataque {
        <<record>>
        +String animacion
        +int duracion
        +int impacto
    }
    class CazarGoal
    class OgroEntity {
        +sentado() boolean
        +transformando() int
    }
    class ReyHada {
        +Ataque[] FORMAS$
        +forma() int
        +nacer()
    }
    class DragonEntity {
        +volando() boolean
    }
    class Habitante
    class Oficio {
        <<enumeration>>
        CAZADOR
        BRUJO
        GUARDIA
        CRIA
        JABALI
    }
    class HadaArraigada {
        +arraigar(BlockPos, Direction)
        +despierta() boolean
        +viva() boolean
    }
    Monster <|-- BestiaEntity
    GeoEntity <|.. BestiaEntity
    BestiaEntity --> "0..1" Ataque : en curso
    BestiaEntity ..> CazarGoal : usa
    BestiaEntity <|-- OgroEntity
    BestiaEntity <|-- ReyHada
    BestiaEntity <|-- DragonEntity
    BestiaEntity <|-- Habitante
    BestiaEntity <|-- HadaArraigada
    OgroEntity ..> ReyHada : se transforma en
    Habitante --> Oficio
```

### Proyectiles, arena y personajes

Estas clases no heredan de `BestiaEntity`: no eligen ataques.

```mermaid
classDiagram
    direction LR
    class ThrowableItemProjectile {
        <<Minecraft>>
    }
    class AbstractArrow {
        <<Minecraft>>
    }
    class Entity {
        <<Minecraft>>
    }
    class Proyectil {
        Lo que lanzan las bestias
    }
    class FlechaDienteEntity {
        Flecha de diente de ogro
    }
    class Raiz {
        Raíz que brota del suelo
    }
    class Flor {
        Flor que lanza un rayo
    }
    class Escena {
        Lo que pone el salón en la pelea
    }
    class Personaje {
        <<abstract>>
        No pelea ni muere
    }
    class Bell
    class Reina
    ThrowableItemProjectile <|-- Proyectil
    AbstractArrow <|-- FlechaDienteEntity
    Entity <|-- Raiz
    Entity <|-- Flor
    Entity <|-- Escena
    Entity <|-- Personaje
    Personaje <|-- Bell
    Personaje <|-- Reina
```

## Paquetes

La flecha va de quien usa a quien es usado. Las **líneas punteadas de doble punta son dependencias circulares**: los dos paquetes se usan entre sí.

```mermaid
flowchart TB
    raiz["Beasts<br/>entrada del mod"]
    mixin["mixin<br/>cambios al juego"]
    client["client<br/>dibujo, sonido y pantallas"]
    red["red<br/>mensajes"]
    item["item<br/>objetos"]
    entity["entity<br/>criaturas y combate"]
    mundo["mundo<br/>bosque, árbol y progreso"]

    raiz --> red & item & entity & mundo
    mixin --> client & mundo
    client --> entity & mundo
    client <-.-> red
    client <-.-> item
    red <-.-> item
    red <-.-> mundo
    item <-.-> entity
    item <-.-> mundo
    entity <-.-> mundo
```

Para no cargar el dibujo, se omite que casi todos los paquetes también usan `Beasts`, donde están los registros de entidades y partículas.

Si algún día se separa el código, hay que empezar por los cruces punteados.

## Secuencia del afilado

El cliente juega y manda la nota; el servidor comprueba y cambia la herramienta.

```mermaid
sequenceDiagram
    actor J as Jugador
    participant P as PantallaAfilado<br/>(cliente)
    participant R as Red<br/>(servidor)
    participant M as MesaAfilado<br/>(servidor)

    J->>M: clic derecho con la herramienta
    alt no se puede afilar
        M-->>J: aviso
    else se puede
        M->>R: abrir(jugador, mesa, herramienta)
        alt mesa ocupada o sin sitio delante
            R-->>J: aviso
        else libre
            R->>R: crea la sesión y coloca al jugador
            R->>M: EN_USO = true
            R->>P: Abrir(mesa, dificultad)
            J->>P: empieza
            P->>R: Resultado(EMPIEZA)
            loop hasta 3 minijuegos, o el primer fallo
                J->>P: juega
            end
            alt falla uno (menos de 40)
                P->>R: Resultado(FALLO)
                R->>R: gasta 25 % de la durabilidad máxima
            else aprueba los tres
                P->>R: Resultado(nota media)
                R->>R: revisa tiempo, distancia, herramienta y mesa
                R-->>J: herramienta afilada
                Note over R,J: con 85 o más, filo perfecto
            end
            P->>R: Resultado(CIERRA)
            R->>M: EN_USO = false
        end
    end
```

Casos especiales:

- **Cerrar la pantalla a mitad** de la partida cuenta como fallo.
- **Desconectarse** libera la mesa sin gastar la herramienta.
