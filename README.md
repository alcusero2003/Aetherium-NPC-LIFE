# AETHERIUM NPC LIFE

Plugin modular de NPC para AETHERIUM. Paper 1.21.4 · Java 21.

## v0.6.0 — Especializaciones militares
- Cada NPC puede tener una especialización militar independiente de su profesión civil y de su rango militar.
- Catálogo: infantería, lanceros, espadachines, escuderos, arqueros, ballesteros, caballería, caballeros, magos de guerra, sanadores, exploradores, infiltradores, ingenieros, operadores de asedio, domadores, guardias, guardia real, comandantes e intendencia.
- La especialización se guarda en el perfil YAML del NPC y se conserva al reiniciar el servidor.
- Los perfiles antiguos se migran automáticamente a «Sin especialización» al cargar; no se pierden datos.
- La especialización es una clasificación organizativa: esta versión no añade todavía armas, habilidades, IA de combate ni bonificaciones automáticas.

### Comandos de especialización
```
/aenpc role <uuid_npc> <especializacion>
/aenpc role-list
/aenpc info <uuid_npc>
```
Ejemplos:
```
/aenpc role UUID arquero
/aenpc role UUID mago_de_guerra
/aenpc role UUID guardia_real
/aenpc role UUID intendente
```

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

Tipos: `escuadra`, `peloton`, `compania`, `batallon`, `regimiento`, `division`, `ejercito`.

Rangos mínimos de liderazgo:
- Escuadra: SUBOFICIAL.
- Pelotón: OFICIAL.
- Compañía: CAPITAN.
- Batallón: COMANDANTE.
- Regimiento y división: GENERAL.
- Ejército: ALTO_COMANDANTE.

## v0.4.0 — Patrullas multipunto
- Rutas con varios puntos persistentes por NPC.
- Comandos para añadir, listar y limpiar puntos.
- PATROL recorre los puntos en ciclo.

## Comandos generales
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
- Todavía no hay combate táctico, formaciones de movimiento coordinado, IA de batalla, economía, contratos, producción profesional, familias ni autonomía avanzada.
- Las órdenes colectivas envían órdenes individuales a cada NPC; aún no ejecutan tácticas de escuadrón ni posiciones de formación.
