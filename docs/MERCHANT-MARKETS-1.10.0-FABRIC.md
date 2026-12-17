# AETHERIUM NPC-LIFE 1.10.0 — Catálogo Fabric de comerciantes

## Experiencia
- Al interactuar con un comerciante, el plugin detecta si el cliente Fabric anuncia el canal de compra.
- Los clientes compatibles reciben un catálogo Fabric con nombre del NPC, artículos, stock y precio AC actual.
- Se puede comprar una unidad o hasta 16 desde la pantalla.
- El catálogo se actualiza después de cada compra.
- Los clientes sin VISUALS siguen usando el inventario Bukkit tradicional.

## Protocolo v1
- S2C `aetherium:market_catalog`: shopId, merchantName, count, (itemKey, stock, unitPriceAc)*.
- S2C `aetherium:market_result`: success y mensaje.
- C2S `aetherium:market_buy`: versión, shopId, itemKey y cantidad.

## Validación
- Sesión temporal de cinco minutos iniciada por interacción real con el NPC.
- El servidor comprueba que la petición corresponde a la tienda abierta.
- El jugador debe seguir a ocho bloques o menos del NPC y en el mismo mundo.
- Cantidad limitada a 1–16.
- No se acepta precio, saldo ni stock enviados por el cliente.
- Economy vuelve a cotizar y ejecuta el checkout transaccional; la entrega queda pendiente para reclamar con el comando existente.
