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
- Integración administrativa opcional con LiteBans mediante API pública; LiteBans conserva comandos, enforcement, almacenamiento e historial.
- No existe motor nativo de sanciones ni fallback de sanciones SQLite. Sin proveedor compatible, SourceAdmin mantiene disponibles todos sus demás módulos y no ofrece gestión de sanciones.
- Los proveedores no compatibles no bloquean SourceAdmin ni desactivan módulos ajenos; su integración se declara no disponible hasta instalar un adaptador verificable.
- Reports, HelpOP y sugerencias persistentes con cooldowns, límites y protección contra duplicados.
- Mantenimiento persistente, whitelist, operadores, anuncios y centro de comandos.
- Auditoría persistente, exportación, GUI configurable, permisos granulares y soporte ES/EN.
- Integraciones opcionales LuckPerms, PlaceholderAPI y notificaciones salientes de Discord mediante HTTPS webhook.
- API pública v1 para addons, lifecycle, estado de módulos y capacidades declaradas del proveedor.

## Persistencia y despliegue

- SQLite es el único backend de almacenamiento propio en esta versión.
- WAL, operaciones serializadas fuera del hilo principal, migraciones y copias de seguridad automáticas.
- El servidor se ejecuta como una única instancia Paper; no hay dependencias de proxy ni servicios externos obligatorios.
- Paper 1.21.11 y Java 21 son la plataforma objetivo.
- Folia no está soportado.

## Limitaciones funcionales conocidas

- La integración de sanciones disponible se limita a LiteBans 0.6.1 y necesita aceptación manual con la versión exacta instalada en staging.
- AdvancedBan, LibertyBans y proveedores desconocidos todavía no tienen adaptadores. No se promete compatibilidad universal automática sin API pública o comandos oficiales documentados.
- El adaptador LiteBans necesita aceptación manual con la versión exacta instalada en staging antes de habilitarlo en producción.
- La integración de mute con SourceChat es opcional y no es requisito de funcionamiento; LiteBans conserva su propio enforcement.
- Discord es webhook saliente; no incluye bot ni dashboard web.
- Los inventarios de jugadores desconectados no se modifican.
- Las sanciones requieren UUID conocido.
- No incluye profiling avanzado, edición completa de atributos, plantillas complejas de objetos ni carga/descarga de mundos.
- El módulo de control de mundos está desactivado por defecto; regiones, protección y spawn pertenecen a SourceCore/SourceWarp.

## Criterio de preproducción

La versión puede pasar a pruebas de preproducción cuando:

1. CI compile con Java 21 y todas las pruebas automatizadas pasen.
2. La integración automatizada en Paper 1.21.11 valide startup, comandos propios, API y recuperación; SourceChat no es requisito de instalación ni de arranque.
3. Los hashes de los JAR entregados se verifiquen.
4. El operador complete la lista manual de staging en `preproduction-checklist.md`, especialmente permisos reales, copias de seguridad, recuperación de inventarios y cualquier proveedor externo que vaya a instalar.

Una build correcta no sustituye la prueba en el servidor real del operador. SourceAdmin no se declara superior a UniversalAdmin, LibertyBans o LiteBans sin pruebas comparables de las capacidades que sí pertenecen al alcance de un solo servidor.
