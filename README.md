# AETHERIUM NPC LIFE

Plugin modular de NPC para AETHERIUM. Paper 1.21.4 · Java 21.

## v0.3.0
- Órdenes persistentes: FOLLOW, GUARD, PATROL e IDLE.
- El motor procesa órdenes cada segundo y usa el pathfinder de Paper.
- Las órdenes conservan mundo y coordenadas en los perfiles YAML.
- /aenpc order <uuid> <seguir|guardar|patrullar|detener>
- /aenpc info muestra la orden actual.

## v0.2.0
- Perfiles persistentes y entidades aldeano vinculadas por UUID.
- Rangos profesionales, militares y de calidad separados.
- Facción y unidad.

## Comandos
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
```

Las órdenes requieren que el NPC tenga una entidad materializada. Para FOLLOW, quien asigna la orden queda como propietario de seguimiento. GUARD y PATROL usan la ubicación del administrador como punto de referencia; en esta primera iteración PATROL es un punto de patrulla/retorno, no una ruta de varios nodos.

## Próximas etapas
- Rutas de patrulla con múltiples puntos y escuadrones.
- Tareas profesionales con producción e inventarios.
- Contratos de aventureros y mercenarios.
- Sistema social, familias, autonomía y liberación.
- Integración opcional real con Citizens y capas visuales futuras.

Citizens figura como soft-dependencia opcional, pero su API aún no está integrada. Los aldeanos actuales son entidades Bukkit/Paper genéricas.
