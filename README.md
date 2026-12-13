# AETHERIUM NPC LIFE

Plugin modular de NPC para AETHERIUM. Paper 1.21.4 · Java 21.

## v0.4.0
- Rutas de patrulla con múltiples puntos guardados en el perfil YAML.
- Comandos para añadir, listar y limpiar puntos de ruta.
- PATROL recorre los puntos en el orden añadido y repite el recorrido en ciclo.
- Si no hay puntos, conserva la patrulla de punto de retorno de versiones anteriores.
- FOLLOW detiene el pathfinding si el propietario no está conectado o está en otro mundo.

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
/aenpc route <uuid> <add|list|clear>
```

Para preparar una ruta, camina hasta cada punto y ejecuta `/aenpc route UUID add`. Repite para cada punto y luego usa `/aenpc order UUID patrullar`. Los puntos se visitan en ciclo. Todos deben estar en el mismo mundo que el NPC; no hay teletransporte entre dimensiones.

## Base funcional anterior
- v0.3.0: órdenes FOLLOW, GUARD, PATROL e IDLE con pathfinder de Paper.
- v0.2.0: perfiles persistentes, aldeanos vinculados por UUID, rangos profesionales/militares/de calidad, facción y unidad.

Citizens está declarado como soft-dependencia, pero su API aún no está integrada. Las entidades actuales son aldeanos Bukkit/Paper genéricos. El sistema de combate, economía, profesiones productivas, contratos, familias y autonomía todavía no está implementado.
