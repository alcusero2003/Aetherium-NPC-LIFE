# AETHERIUM NPC LIFE

Plugin de NPC para AETHERIUM. Proyecto nuevo, independiente de los antiguos repositorios eliminados.

## Objetivo
Sistema modular de personajes no jugadores para Paper 1.21.4 y Java 21:
- Profesiones y progresión profesional.
- Jerarquía militar separada de la calidad individual.
- Aventureros, gremios y misiones.
- Mercenarios, compañías y contratos.
- NPC esclavizados como estado social ficticio configurable, con liberación y vías de autonomía.
- Relaciones, familias, diálogo, autonomía y simulación del mundo.
- Integración opcional con Citizens y API de AETHERIUM.

Las deidades no se implementan como entidades NPC físicas.

## Estado
**Versión 0.1.0 — Fundación del dominio y persistencia.**

Esta versión inicia el modelo de datos y comandos administrativos. No representa todavía el sistema completo de simulación, combate, diálogos ni interfaces.

## Requisitos
- Minecraft Java / Paper 1.21.4
- Java 21
- Gradle 8.10 o compatible

## Compilar
```bash
gradle clean build
```

El JAR se genera en `build/libs/`.

## Comandos iniciales
- `/aenpc create <nombre> <profesion>`
- `/aenpc list`
- `/aenpc info <uuid>`
- `/aenpc help`

Permiso: `aetherium.npc.admin`

## Principios de diseño
1. Rango profesional, jerarquía militar y calidad son progresiones independientes.
2. Los NPC conservan sus datos al reiniciar el servidor.
3. Ningún servicio/API de pago es obligatorio.
4. La simulación distante debe ser configurable y económica en recursos.
5. Los módulos se integran mediante interfaces estables, evitando duplicar NPC o comandos de otros plugins.
