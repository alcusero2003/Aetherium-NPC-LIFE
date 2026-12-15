# AETHERIUM NPC LIFE

## v1.8.0 — Elyndra, La Primera Existencia
- Se incorpora un NPC único para el lobby principal: Elyndra, La Primera Existencia.
- Se crea desde la ubicación del administrador y guarda mundo, coordenadas, orientación e identidad en `architect.yml`.
- La entidad se protege contra daño, no desaparece por distancia, no recoge objetos, no tiene IA de movimiento y no colisiona con jugadores.
- Se identifica con PersistentDataContainer para que la interacción no afecte a otros aldeanos.
- Al hacer clic derecho, inicia un diálogo por etapas: bienvenida, origen de la colisión de mundos, libertad de roles y exploración Celestial/Dracónica.
- El NPC se restaura al reiniciar el servidor si estaba configurado; no se duplica si la entidad persistente sigue cargada.

### Comandos de Elyndra
```text
/aenpc elyndra create
/aenpc elyndra status
/aenpc elyndra respawn
/aenpc elyndra remove
```
`create` debe ejecutarse dentro del lobby, en el lugar y mirando hacia donde quieras que aparezca Elyndra. `remove` desactiva y retira la entidad; no elimina los demás perfiles NPC.

**Alcance de esta primera entrega:** el diálogo avanza al volver a hacer clic derecho. Todavía no abre una GUI ni ejecuta teletransportes a portales; esas acciones se conectarán cuando se definan los destinos reales del lobby. La apariencia actual usa un aldeano protegido como entidad provisional de servidor; la apariencia femenina anime y el modelo personalizado todavía no están implementados; la skin/modelo anime personalizado se integrará después mediante el sistema visual del cliente.

# AETHERIUM NPC LIFE

## v1.5.0 — IA de mando estratégico
- Se añade `StrategicCommandService`, una IA propia basada en reglas, sin API externa ni servicio de pago.
- Cada unidad puede activar o desactivar su mando estratégico de forma independiente; queda persistido en YAML.
- El comandante evalúa NPC aliados materializados y monstruos hostiles cercanos, y decide entre asalto, mantener posición o retirada según la relación de fuerzas.
- Si las amenazas superan a la fuerza local, intenta solicitar apoyo a una unidad hermana cercana de la misma facción, activándola en posición defensiva.
- Las decisiones incluyen fuerza estimada, amenazas, orden elegida, motivo y refuerzo solicitado.
- Se registra cada cambio estratégico en `strategic-decisions.log`; también se puede consultar el estado de la última evaluación.
- El ciclo estratégico es ligero, se ejecuta en el hilo principal y limita la frecuencia de evaluación por unidad.

### Comandos de mando estratégico
```
/aenpc strategy enable <uuid_unidad>
/aenpc strategy disable <uuid_unidad>
/aenpc strategy status <uuid_unidad>
/aenpc strategy log <uuid_unidad>
/aenpc strategy log recent
```
**Alcance y límites:** esta primera IA de mando evalúa combates locales contra monstruos hostiles vanilla. No simula todavía inteligencia diplomática, moral, suministros reales, PvP, batallas entre facciones NPC ni rutas estratégicas entre objetivos de campaña. La solicitud de refuerzos se limita a unidades hermanas con comandante materializado y de la misma facción, dentro del rango configurado. La compilación CI no sustituye pruebas dentro de Paper 1.21.4.


## v1.4.0 — IA territorial propia
- Se incorpora `TerritoryAiService`, independiente del combate general de NPC.
- Las guarniciones ocupan puestos alrededor del objetivo y vuelven a ellos cuando no hay amenazas.
- Detectan NPC registrados de la facción enemiga que participa en esa campaña, los persiguen dentro del radio territorial y los combaten.
- Los objetivos se disputan por presencia real de NPC cargados: si solo una facción mantiene presencia, comienza el tiempo de captura; si aparecen ambas, la captura se disputa y se pausa.
- Al mantenerse presencia sin oposición durante el tiempo configurado, el objetivo cambia automáticamente de controlador y se guarda en YAML.
- La IA no ataca jugadores, no procesa entidades descargadas y trabaja en el hilo principal de Paper.
- El procesamiento limita la cantidad de objetivos por ciclo para controlar el coste de CPU.

### Configuración de IA territorial
```yaml
territory-ai:
  enabled: true
  tick-interval: 40
  max-objectives-per-cycle: 12
  capture-seconds: 20
```

**Alcance actual:** esta IA es una primera inteligencia territorial táctica: guarnición, puestos defensivos, detección de fuerzas rivales y captura disputada. No simula todavía suministros, moral, asedios, rutas estratégicas entre regiones, construcción de fortificaciones ni batallas fuera de entidades cargadas. El movimiento depende del pathfinder de Paper y de que los NPC estén materializados como mobs compatibles.


## v1.3.0 — Territorios y guarniciones
- Cada objetivo estratégico ahora tiene un radio territorial configurable (8–256 bloques; predeterminado: 32).
- Se puede asignar una unidad militar como guarnición de un objetivo y retirarla después.
- La asignación valida que la unidad exista, tenga miembros y que todos sus NPC pertenezcan a una de las facciones participantes de la campaña.
- Radio y guarnición se guardan junto con el objetivo en YAML y sobreviven reinicios.
- La inspección de campaña muestra radio territorial y UUID de guarnición.

### Comandos territoriales
```
/aenpc campaign radius <uuid_campaña> <id_objetivo> <8-256>
/aenpc campaign garrison <uuid_campaña> <id_objetivo> <uuid_unidad|quitar>
```

**Límites:** el radio define el área estratégica y permite organizar defensas, pero esta versión todavía no captura territorios automáticamente, no detecta presencia enemiga, no crea fronteras visuales ni inicia combates entre facciones. El control sigue siendo administrativo. Las guarniciones quedan registradas, pero todavía no reciben IA exclusiva de defensa territorial.


Plugin modular de NPC para AETHERIUM. Paper 1.21.4 · Java 21.

## v1.2.0 — Campañas militares y objetivos estratégicos
- Campañas persistentes entre dos facciones, con UUID propio y estados **En curso**, **Tregua** y **Finalizada**.
- Objetivos estratégicos con identificador, nombre, mundo y coordenadas guardados en YAML.
- Registro de objetivos desde la ubicación del administrador dentro del juego.
- Control de objetivo asignable a una de las dos facciones participantes.
- Listado e inspección de campañas y sus objetivos.
- Los datos se cargan al iniciar y se guardan al cambiar campañas y al apagar el plugin.
- Una campaña finalizada queda cerrada; no se puede reabrir accidentalmente.

### Comandos de campaña
```
/aenpc campaign create <nombre> <faccion_atacante> <faccion_defensora>
/aenpc campaign list
/aenpc campaign info <uuid>
/aenpc campaign objective-add <uuid> <id> <nombre>
/aenpc campaign control <uuid> <id_objetivo> <faccion>
/aenpc campaign truce <uuid>
/aenpc campaign resume <uuid>
/aenpc campaign end <uuid>
```

**Límites de esta etapa:** el control de objetivos se asigna manualmente por administración; todavía no hay captura automática, fronteras, asedios físicos, daño a estructuras, economía de guerra, moral, bajas ni combate entre NPC de facciones rivales. El combate automático existente sigue limitado a monstruos hostiles, no a jugadores ni a NPC de otras facciones.

## v1.1.0 — Apoyo de retaguardia y operadores de asedio
- **Operador de asedio:** pasa a ser una especialización de ataque a distancia de largo alcance (hasta 24 bloques), con proyectil más lento, mayor daño y cadencia más pausada. Es una conducta de combate con proyectil Bukkit; todavía no representa una catapulta, balista ni máquina de asedio construible.
- **Ingeniero militar:** permanece cerca de su comandante, prioriza amenazas próximas a él y presta defensa local en vez de perseguir enemigos por todo el campo.
- **Intendente:** acompaña al comandante a corta distancia y evita abandonar la retaguardia por amenazas lejanas; puede defenderse de enemigos que se acerquen.
- **Domador de guerra:** acompaña al elemento de mando y responde a amenazas cercanas, como función de apoyo. La gestión real de monturas y bestias queda para una versión posterior.
- **Mantener posición:** respeta el alcance extendido del operador de asedio.
- Se conserva el filtro de objetivos: el combate automático solo selecciona monstruos hostiles, nunca jugadores.

### Roles incorporados a la conducta táctica
```
/aenpc role <uuid_npc> ingeniero
/aenpc role <uuid_npc> operador_de_asedio
/aenpc role <uuid_npc> intendente
/aenpc role <uuid_npc> domador
```

**Límites:** el ingeniero no construye fortificaciones automáticamente; el operador de asedio usa un proyectil Bukkit y no crea máquinas ni destruye bloques; el domador todavía no invoca ni administra monturas. La compilación CI no sustituye una prueba dentro de Paper 1.21.4.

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


## v1.6.0 — estados sociales administrables

- Se incorpora `NpcSocialStatus` con los estados `LIBRE`, `ESCLAVIZADO`, `LIBERADO`, `FUGADO` y `REBELDE`.
- El administrador puede asignar el estado con `/aenpc social <uuid_npc> <estado>`; el estado se conserva en el perfil persistente.
- `/aenpc info <uuid>` muestra el estado social existente.
- Los estados `ESCLAVIZADO` y `REBELDE` marcan el perfil como no liberado; los demás lo marcan como liberado.

**Límite explícito:** esta versión implementa el registro y la administración del estado social. No implementa todavía compraventa, contratos, economía propia, misiones de liberación, fugas automáticas, rebeliones autónomas ni comportamiento diario de esclavos. Esas mecánicas requieren sus sistemas de economía/eventos y no se simulan con un simple cambio de etiqueta.


## v1.7.0 — progresión de calidad para todas las profesiones

- Se incorpora progresión independiente de calidad para cualquier perfil NPC: F → E → D → C → B → A → S → SS → SSS → SSS+ → LEGENDARIO → MITICO.
- La experiencia de calidad queda persistida por NPC en `quality-experience`; los archivos antiguos se cargan con cero puntos sin perder datos.
- Comandos administrativos: `/aenpc ranks info <uuid_npc>`, `/aenpc ranks xp <uuid_npc> <cantidad>`, `/aenpc ranks promote <uuid_npc>` y `/aenpc ranks assign <uuid_npc> <rango>`.
- El umbral se configura en `progression.quality-xp-per-rank` (predeterminado: 100 puntos). El mérito sobrante se conserva al promover.
- El mérito se concede únicamente mediante el comando administrativo; no se simula progresión automática por combate, trabajo o nivel.
- El rango de calidad no concede autoridad ni liderazgo: estos datos siguen separados en `military-rank` y `MilitaryUnit`.
- Compatibilidad de esta versión: Paper 1.21.4 y Java 21.



## v1.8.1 — Elyndra, la Primera Existencia
- Se reemplaza el concepto anterior de Aevian por **Elyndra**, primera existencia y Santa del Arquitecto.
- Elyndra sirve al Arquitecto y no se presenta como creadora ni como igual a él.
- Su identidad única queda guardada como `elyndra_first_existence` en `elyndra.yml`, con restauración al reiniciar y protección contra daño.
- Comandos: `/aenpc elyndra create|status|respawn|remove` (también acepta `/aenpc santa`).
- La entidad actual es un marcador provisional basado en aldeano de Paper. La skin femenina, modelo 3D, animaciones y efectos celestiales se integrarán posteriormente con AETHERIUM-VISUALS/Aetherium-3D.
