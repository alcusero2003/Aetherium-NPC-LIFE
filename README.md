# AETHERIUM NPC LIFE

Plugin modular de NPC para AETHERIUM — Paper 1.21.4 / Java 21.

## Version 0.2.0
Esta versión añade:
- Generación de NPC físicos como aldeanos persistentes.
- Vinculación del perfil lógico con el UUID de la entidad.
- Guardado de mundo y coordenadas de aparición.
- Comandos para profesión, rango profesional, rango militar, calidad, facción y unidad.
- Catálogos independientes para rangos profesionales, militares y calidad.
- Citizens declarado como dependencia opcional futura; la generación actual funciona sin Citizens.

## Comandos
- `/aenpc create <nombre> <profesion>`
- `/aenpc spawn <uuid>` — genera el NPC en tu posición.
- `/aenpc despawn <uuid>` — retira la entidad sin borrar su perfil.
- `/aenpc list`
- `/aenpc info <uuid>`
- `/aenpc profession <uuid> <rango>`
- `/aenpc military <uuid> <rango>`
- `/aenpc quality <uuid> <rango>`
- `/aenpc faction <uuid> <nombre>`
- `/aenpc unit <uuid> <nombre>`

Permiso: `aetherium.npc.admin`.

## Separación de progresiones
- Profesional: APRENDIZ, OFICIAL, EXPERTO, MAESTRO, GRAN_MAESTRO.
- Militar: RECLUTA, SOLDADO, VETERANO, ELITE, SUBOFICIAL, OFICIAL, CAPITAN, COMANDANTE, GENERAL, ALTO_COMANDANTE.
- Calidad: F, E, D, C, B, A, S, SS, SSS, SSS+, LEGENDARIO, MITICO.

Un rango militar no modifica la calidad de combate ni el rango profesional.

## Persistencia
Cada perfil se guarda en `plugins/Aetherium-NPC-LIFE/npcs/<uuid>.yml`.
La entidad física actual es un aldeano de Bukkit; el renderizado avanzado, modelos, diálogos y comportamiento autónomo pertenecen a etapas posteriores.

## Compilar
```bash
gradle clean build
```
