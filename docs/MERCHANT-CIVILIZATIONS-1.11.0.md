# AETHERIUM NPC-LIFE 1.11.0 — Vinculación automática con mercados de civilizaciones

## Integración
- Un comerciante NPC sin tienda vinculada manualmente puede resolver su tienda desde AETHERIUM-CIVILIZATIONS.
- La búsqueda utiliza primero el UUID estable del perfil NPC y, como alternativa, el UUID de la entidad materializada.
- El mercado conserva el mundo de origen declarado por Civilizations; NPC-LIFE solo lo abre cuando el comerciante está en ese mundo.
- Las compras Fabric y Bukkit siguen usando Economy como autoridad de precio, saldo, stock y checkout.
- Un enlace manual con `/aenpc merchant link` tiene prioridad sobre la resolución automática.

## Configuración
1. Crear un perfil comerciante: `/aenpc create <nombre> MERCHANT`.
2. Copiar el UUID de perfil mostrado por NPC-LIFE.
3. Crear el mercado: `/aeciv market create <shopId> <civId> <uuidPerfilNPC> <worldId> <nombre> [precioBase] [stockObjetivo]`.
4. Añadir existencias: `/aeciv market stock <shopId> <MATERIAL> <cantidad>`.
5. Materializar el NPC en el mundo indicado y hablar con él.

No es obligatorio ejecutar `/aenpc merchant link` para mercados creados en Civilizations. Si existe un enlace manual, ese enlace prevalece.
