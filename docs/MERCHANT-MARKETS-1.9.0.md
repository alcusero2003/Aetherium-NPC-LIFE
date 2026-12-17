# NPC-LIFE 1.9.0 — comerciantes de civilizaciones

## Vincular un comerciante
1. Crear una civilización y un mercado en AETHERIUM-CIVILIZATIONS:
   - `/aeciv market create <shopId> <civId> <npcId> <worldId> <nombre> [precioBase] [stockObjetivo]`
   - `/aeciv market stock <shopId> <MATERIAL> <cantidad>`
2. Crear un NPC con profesión `MERCHANT` y materializarlo:
   - `/aenpc create <nombre> MERCHANT`
   - `/aenpc spawn <uuid_npc>`
3. Vincular el perfil al mercado:
   - `/aenpc merchant link <uuid_npc> <shopId>`

Al hacer clic derecho sobre el NPC se abre el inventario de su tienda. Click compra una unidad; shift+click intenta comprar hasta 16. Los precios y el stock se consultan al proveedor autoritativo de Economy en el servidor.

La compra acredita el tesoro de la civilización, reduce stock en SQLite y crea una entrega pendiente. El jugador la recibe con `/tienda reclamar`.

## Dependencias
- Paper 1.21.4, Java 21.
- AETHERIUM Economy 0.4.2 recomendado/softdepend.
- Citizens sigue siendo opcional para NPC especiales como Aelyra.

Si Economy no está instalado o su servicio no está registrado, el NPC no abre un mercado falso: informa que el comercio no está disponible.
