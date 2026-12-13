# AETHERIUM NPC LIFE

Plugin modular de NPC para AETHERIUM. Paper 1.21.4 · Java 21.

## v1.0.0 — Conducta de combate por especialización
- **Arqueros, ballesteros y magos de guerra:** mantienen una distancia de combate, retroceden si el enemigo se acerca demasiado y buscan una posición de tiro si queda fuera de alcance.
- **Caballería:** intenta rodear al objetivo por un flanco antes de entrar en alcance de ataque.
- **Guardias, guardia real, escuderos y caballeros:** protegen al líder asignado, interceptando monstruos que se acerquen a él; si no hay amenaza, vuelven a su lado.
- **Sanadores:** continúan priorizando miembros heridos de la formación.
- **Órdenes de unidad:** asalto, mantener posición y retirada se aplican también a las unidades subordinadas; los perfiles de NPC reciben el estado de combate correspondiente.
- Se filtran aliados de otros mundos durante la selección de objetivos y curación para evitar comparaciones de distancia inválidas.
- El objetivo automático sigue limitado a monstruos hostiles; los jugadores nunca son seleccionados como objetivos.

### Comandos
```
/aenpc battle <uuid_unidad> <asalto|mantener|retirada>
/aenpc combat <uuid_unidad> <activar|desactivar>
/aenpc formation leader <uuid_unidad> <uuid_npc>
```

**Límites:** la caballería realiza una maniobra de flanqueo por pathfinder, no una carga montada real; los arqueros usan proyectiles Bukkit básicos; la protección de comandante se limita al radio de detección y los caminos navegables. No hay aún formaciones físicas dinámicas, animaciones, cobertura de obstáculos, duelos PvP, guerra entre facciones ni IA fuera de chunks cargados. La prueba de GitHub Actions valida compilación, no comportamiento dentro del servidor.

## v0.9.0 — Coordinación táctica de escuadrones
- La orden de batalla se guarda en cada unidad y se hereda a todas sus unidades subordinadas.
- El comandante asignado determina el objetivo hostil compartido de su unidad; si no está disponible, se usa un miembro activo como referencia.
- **Asalto:** la unidad se activa y coordina su avance contra monstruos hostiles cercanos.
- **Mantener posición:** los miembros solo atacan amenazas que se aproximan a su posición defensiva.
- **Retirada:** los NPC dejan de atacar y usan el pathfinder para alejarse de monstruos cercanos.
- Los sanadores de campaña priorizan aliados heridos de su propia formación y recuperan una pequeña cantidad de salud con enfriamiento.
- Las órdenes de batalla y el estado de combate se guardan en YAML. Las unidades creadas antes de v0.9.0 cargan con orden de asalto por defecto.
- El combate automático continúa excluyendo jugadores como objetivos.

### Comando de comandante
```
/aenpc battle <uuid_unidad> <asalto|mantener|retirada>
/aenpc combat <uuid_unidad> <activar|desactivar>
```
El comando se aplica a la unidad indicada y a toda su jerarquía subordinada. Para una retirada, los NPC necesitan tener entidad materializada y una ruta navegable.

**Límites de esta entrega:** la coordinación comparte el objetivo por unidad, pero todavía no hay batallas entre ejércitos, captura de territorios, moral, bajas estratégicas, cobertura real, habilidades mágicas, animaciones ni simulación fuera de los chunks cargados. La curación es básica y no sustituye un sistema de magia/sanación definitivo.

## v0.8.0 — Combate táctico básico por unidades
- Activación y desactivación persistente del estado de combate por unidad, incluyendo sus subordinadas.
- Los NPC activos detectan monstruos hostiles cercanos en un radio de 18 bloques y usan el pathfinder de Paper para acercarse.
- Infantería y roles cuerpo a cuerpo realizan ataques con daño ajustado por especialización.
- Arqueros, ballesteros y magos de guerra disparan proyectiles con tiempos de recarga propios.
- El sistema no selecciona jugadores como objetivos; el combate automático se limita a monstruos hostiles.
- Solo procesa entidades cargadas y ejecuta un ciclo ligero cada 10 ticks; no crea una tarea por NPC.
- El estado de combate se guarda en cada perfil y en el archivo de la unidad. Las unidades antiguas cargan con combate desactivado.

### Comandos de combate
```
/aenpc combat <uuid_unidad> <activar|desactivar>
/aenpc tactics <uuid_unidad> <linea|columna|cuña|circulo>
```
Activa el combate después de desplegar una unidad. Para detenerlo, desactívalo. Los NPC deben estar materializados y tener camino navegable.

**Límite de esta entrega:** es una primera IA de combate contra monstruos vanilla, no una simulación completa de guerra. Todavía no hay selección de objetivos por comandante, combate entre ejércitos, habilidades mágicas reales, animaciones, equipo/armas por clase, curación automática, moral, bajas estratégicas ni órdenes de asalto/retirada. El rol de mago de guerra usa un proyectil básico como marcador visual, no un sistema de hechicería final.

## v0.7.0 — Posicionamiento táctico y formaciones de batalla
- Formaciones configurables por unidad: línea, columna, cuña y círculo defensivo.
- La formación elegida se guarda en el archivo YAML de la unidad y sobrevive reinicios.
- Al desplegar, cada miembro recibe un destino individual calculado desde la posición y orientación del comandante.
- Distribución por especialización: arqueros, ballesteros y magos de guerra se colocan detrás; sanadores e intendencia en retaguardia; exploradores avanzan; caballería y caballeros reciben separación lateral.
- Las unidades subordinadas se incluyen al desplegar una formación.
- El movimiento usa el pathfinder de Paper y las órdenes GUARD ya existentes; no crea tareas por NPC ni bucles de alta frecuencia.

### Comando táctico
```
/aenpc tactics <uuid_unidad> <linea|columna|cuña|circulo>
```
Ejemplo: colócate en el punto donde quieres formar la unidad, mira hacia el frente y ejecuta:
```
/aenpc tactics UUID linea
/aenpc tactics UUID columna
/aenpc tactics UUID cuña
/aenpc tactics UUID circulo
```
La orientación de tu mirada define el frente de la formación.

**Límite de esta entrega:** esto implementa despliegue y posicionamiento coordinado, no combate completo. Todavía no hay selección automática de enemigos, daño, habilidades, moral, bajas, cobertura, animaciones ni IA táctica autónoma. Los NPC deben estar materializados y disponer de camino navegable para alcanzar sus posiciones.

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
- No se implementan aún combate real, IA de batalla autónoma, daño, contratos, producción profesional, familias ni autonomía avanzada.
