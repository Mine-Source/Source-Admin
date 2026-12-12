# SourceAdmin — alcance y objetivo competitivo

SourceAdmin está diseñado para **un único servidor Paper**. Su objetivo es ofrecer una suite administrativa completa, segura y ligera, sin invadir las responsabilidades de los demás plugins del ecosistema Source.

No se implementarán en esta etapa BungeeCord, Velocity, proxies, control plane, sincronización entre instancias ni almacenamiento compartido. No son requisitos de esta versión ni bloquean su preproducción.

## Límites del ecosistema Source

- **SourceCore:** Essentials, protección y rendimiento.
- **SourceChat:** formato, canales, filtros y moderación del chat. SourceAdmin conserva su canal privado de staff; no depende de SourceChat.
- **SourceEconomy:** economía y saldos.
- **SourceWarp:** homes, warps, RTP y spawn.
- **SourceCosmetic:** cosméticos y efectos visuales.
- **SourceGames:** minijuegos, eventos y recompensas.

SourceAdmin no duplica esos dominios.

## Capacidades incluidas

- Administración de jugadores, herramientas, inventarios online, snapshots recuperables y notas.
- Staff mode persistente, vanish, freeze y staff chat.
- Integración administrativa opcional con LiteBans, AdvancedBan 2.3.0 y LibertyBans 1.1.4. Solo se activa un proveedor conocido a la vez y requiere aceptación manual de versión exacta.
- LiteBans conserva su API y comandos namespaced; AdvancedBan y LibertyBans reciben las mutaciones a través de sus propios comandos para preservar permisos y exenciones. LibertyBans API se usa para lectura e historial.
- No existe motor nativo de sanciones ni fallback SQLite. Los proveedores conservan autoridad sobre persistencia, enforcement y expiración; SourceAdmin no escribe en sus tablas.
- Reports, HelpOP y sugerencias persistentes con cooldowns, límites y protección contra duplicados.
- Mantenimiento persistente, whitelist, operadores, anuncios y centro de comandos.
- Auditoría persistente, exportación, GUI configurable, permisos granulares y soporte ES/EN.
- Integraciones opcionales LuckPerms, CoreProtect API v13+, PlaceholderAPI y notificaciones salientes de Discord mediante HTTPS webhook.

## Persistencia y despliegue

- SQLite es el único backend de almacenamiento propio en esta versión.
- WAL, operaciones serializadas fuera del hilo principal, migraciones y copias de seguridad automáticas.
- El servidor se ejecuta como una única instancia Paper; no hay dependencias de proxy ni servicios externos obligatorios.
- Paper 1.21.11 y Java 21 son la plataforma objetivo.
- Folia no está soportado.

## Limitaciones funcionales conocidas

- Los adaptadores de sanciones LiteBans, AdvancedBan y LibertyBans necesitan validación con sus JAR oficiales y aceptación manual de versión exacta en staging.
- Los proveedores desconocidos solo se detectan para evitar selección ambigua; no se integran ni se modifican sus sanciones.
- Discord es webhook saliente; no incluye bot ni dashboard web.
- Los inventarios de jugadores desconectados no se modifican.
- Las sanciones requieren UUID conocido.
- No incluye profiling avanzado, edición completa de atributos, plantillas complejas de objetos ni carga/descarga de mundos.
- El módulo de control de mundos está desactivado por defecto; regiones, protección y spawn pertenecen a SourceCore/SourceWarp.

## Criterio de preproducción

La versión puede pasar a pruebas de preproducción cuando:

1. CI compile con Java 21 y todas las pruebas automatizadas pasen.
2. La integración automatizada en Paper 1.21.11 valide startup, comandos propios, persistencia y recuperación; SourceChat no es requisito de instalación ni de arranque.
3. Los hashes de los JAR entregados se verifiquen.
4. El operador complete la lista manual de staging en `preproduction-checklist.md`, especialmente permisos reales, copias de seguridad, recuperación de inventarios y cualquier proveedor externo que vaya a instalar.

Una build correcta no sustituye la prueba en el servidor real del operador. SourceAdmin no se declara superior a UniversalAdmin, LibertyBans o LiteBans sin pruebas comparables de las capacidades que sí pertenecen al alcance de un solo servidor.

## Integración CoreProtect

CoreProtect es la fuente de verdad para historial de bloques, entidades, contenedores y transacciones de objetos. SourceAdmin consulta mediante API v13 fuera del hilo principal, con ventana de 30 días y límite combinado de 100 entradas mostradas. No se incluye historial de chat/comandos ni rollbacks/restores en esta integración inicial.

## Diagnóstico operacional

La pantalla de diagnóstico reúne versiones de Paper/Java, memoria y threads de la JVM, estado de los módulos, estado/capacidades de integraciones y una consulta de salud SQLite ejecutada en el hilo de base de datos. No realiza escaneos costosos ni consultas síncronas desde el hilo principal.

## Poka-Yoke y protección de operaciones

Las acciones de alto impacto requieren confirmación en dos etapas con revalidación de permisos. Las operaciones de inventario conservan snapshots previos, las mutaciones de permisos preservan nodos contextuales/temporales y las integraciones de sanciones fallan cerradas ante ambigüedad o versión no aceptada.
