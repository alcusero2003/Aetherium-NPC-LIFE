# AETHERIUM NPC LIFE

Plugin modular de NPC para AETHERIUM. Paper 1.21.4 · Java 21.

## v0.5.0 — Organización militar
- Formaciones persistentes: escuadra, pelotón, compañía, batallón, regimiento, división y ejército.
- Unidades subordinadas mediante jerarquía padre-hijo.
- Membresía exclusiva: un NPC solo puede pertenecer directamente a una formación a la vez.
- Líderes de unidad con rango militar mínimo según el escalón.
- Órdenes colectivas que alcanzan a los miembros de la unidad y a todas sus formaciones subordinadas.
- Datos de las formaciones guardados en archivos YAML independientes.

### Comandos militares
```
/aenpc formation create <nombre> <tipo> [uuid_padre]
/aenpc formation list
/aenpc formation info <uuid_unidad>
/aenpc formation join <uuid_unidad> <uuid_npc>
/aenpc formation leave <uuid_unidad> <uuid_npc>
/aenpc formation leader <uuid_unidad> <uuid_npc>
/aenpc formation order <uuid_unidad> <guardar|patrullar|detener>
```

Tipos disponibles: `escuadra`, `peloton`, `compania`, `batallon`, `regimiento`, `division`, `ejercito`.

Rangos mínimos de liderazgo:
- Escuadra: SUBOFICIAL.
- Pelotón: OFICIAL.
- Compañía: CAPITAN.
- Batallón: COMANDANTE.
- Regimiento y división: GENERAL.
- Ejército: ALTO_COMANDANTE.

Para crear una jerarquía, crea primero la formación superior y después crea sus unidades hijas indicando el UUID de la superior. Ejemplo: ejército → división → regimiento → batallón → compañía → pelotón → escuadra. Las órdenes colectivas recorren todas las unidades descendientes.

## v0.4.0 — Patrullas multipunto
- Rutas con varios puntos persistentes por NPC.
- Comandos para añadir, listar y limpiar puntos.
- PATROL recorre los puntos en ciclo.

### Comandos generales
```
/aenpc create <nombre> <profesion>
/aenpc list
/aenpc info <uuid>
/aenpc spawn <uuid>
/aenpc despawn <uuid>
/aenpc profession <uuid> <rango>
/aenpc military <uuid> <rango>
/aenpc quality <uuid> <rango>
/aenpc faction <uuid> <nombre>
/aenpc unit <uuid> <nombre>
/aenpc order <uuid> <seguir|guardar|patrullar|detener>
/aenpc route <uuid> <add|list|clear>
```

## Estado y límites
- v0.3.0: órdenes FOLLOW, GUARD, PATROL e IDLE mediante el pathfinder de Paper.
- v0.2.0: perfiles persistentes, entidades aldeano vinculadas por UUID y rangos separados.
- Citizens está declarado como soft-dependencia, pero su API aún no está integrada.
- Las entidades actuales son aldeanos Bukkit/Paper genéricos.
- El sistema todavía no incluye combate táctico, formaciones de movimiento en bloque, IA de batalla, economía, contratos, producción profesional, familias ni autonomía avanzada.
- Las órdenes colectivas actuales envían una orden individual a cada NPC miembro; no simulan todavía tácticas de escuadrón ni movimiento coordinado con posiciones.

