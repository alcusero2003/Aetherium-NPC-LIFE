# Integración de habitantes de civilizaciones — 1.6.0

## Separación de responsabilidades
- AETHERIUM-CIVILIZATIONS es propietario de la identidad social de cada habitante: civilización, asentamiento, hogar/familia, especie, edad simulada, ciudadanía, empleo, reputación, relaciones, inventario económico y memoria social.
- Aetherium-NPC-LIFE es propietario de la entidad NPC materializada: spawn/despawn, navegación, rutinas físicas, combate, órdenes, formaciones, guardias y control táctico.
- AETHERIUM-ECONOMY-AC es propietario de saldos, pagos, precios y transacciones.
- AETHERIUM-VISUALS/Aetherium-3D presentan retratos, ropa, diálogos, animaciones y efectos.

## Ciclo de vida de un habitante
1. Civilizations crea o actualiza un registro persistente de habitante.
2. NPC-LIFE recibe un snapshot validado y materializa el NPC si la región está activa y el presupuesto de entidades lo permite.
3. NPC-LIFE devuelve estado de materialización y eventos de presencia/desaparición.
4. Civilizations decide empleo, hogar, comercio, migración, relaciones y consecuencias políticas.
5. Si el asentamiento queda lejos o descargado, el NPC se simula por ciclos agregados y no permanece como entidad Bukkit activa.

## Reglas
- Un NPC no requiere cuenta ni jugador conectado.
- Los NPC civiles no se convierten automáticamente en soldados por pertenecer a una civilización; el gobierno puede reclutarlos mediante reglas de profesión y consentimiento/estado social del mundo.
- Las órdenes militares, formaciones y combate siguen perteneciendo a NPC-LIFE.
- El cliente no puede crear habitantes, asignar ciudadanía, alterar lealtad ni ordenar guerras.
- Las identidades persistentes usan IDs propios; UUID de entidad Bukkit solo identifica la instancia materializada.
- No ejecutar IA completa para todos los habitantes cada tick. Mantener presupuestos por mundo, región y distancia.
