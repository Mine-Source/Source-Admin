# SourceAdmin — alcance y objetivo competitivo

SourceAdmin está diseñado para **un único servidor Paper**. Su objetivo es ofrecer una suite administrativa completa, segura y ligera, sin invadir las responsabilidades de los demás plugins del ecosistema Source.

No se implementarán en esta etapa BungeeCord, Velocity, proxies, control plane, sincronización entre instancias ni almacenamiento compartido. No son requisitos de esta versión ni bloquean su preproducción.

## Límites del ecosistema Source

- **SourceCore:** Essentials, protección y rendimiento.
- **SourceChat:** formato, canales, filtros y moderación del chat. SourceAdmin conserva las sanciones administrativas y el canal privado de staff.
- **SourceEconomy:** economía y saldos.
- **SourceWarp:** homes, warps, RTP y spawn.
- **SourceCosmetic:** cosméticos y efectos visuales.
- **SourceGames:** minijuegos, eventos y recompensas.

SourceAdmin no duplica esos dominios.

## Capacidades incluidas

- Administración de jugadores, herramientas, inventarios online, snapshots recuperables y notas.
- Staff mode persistente, vanish, freeze y staff chat.
- Sanciones nativas SQLite: ban/tempban, mute/tempmute, kick, warn, revocación, historial y expiración.
- Integración opcional con LiteBans mediante API pública; LiteBans conserva la autoridad de sus sanciones.
- Protección preventiva frente a autoridades de sanciones incompatibles para evitar dos sistemas activos a la vez.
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

- No hay sanciones IP nativas ni investigación de cuentas alternativas.
- AdvancedBan y LibertyBans se detectan para evitar doble autoridad, pero no tienen adaptadores; si están activos, SourceAdmin desactiva su módulo nativo de sanciones.
- El adaptador LiteBans necesita aceptación manual con la versión exacta instalada en staging antes de habilitarlo en producción.
- El puente `sourceadmin.muted` refleja las sanciones creadas o revocadas desde SourceAdmin; no promete detectar en vivo todos los cambios externos de LiteBans para jugadores conectados.
- Discord es webhook saliente; no incluye bot ni dashboard web.
- Los inventarios de jugadores desconectados no se modifican.
- Las sanciones requieren UUID conocido.
- No incluye profiling avanzado, edición completa de atributos, plantillas complejas de objetos ni carga/descarga de mundos.
- El módulo de control de mundos está desactivado por defecto; regiones, protección y spawn pertenecen a SourceCore/SourceWarp.

## Criterio de preproducción

La versión puede pasar a pruebas de preproducción cuando:

1. CI compile con Java 21 y todas las pruebas automatizadas pasen.
2. La integración automatizada en Paper 1.21.11 valide startup, comandos, API, recuperación y comunicación con SourceChat.
3. Los hashes de los JAR entregados se verifiquen.
4. El operador complete la lista manual de staging en `preproduction-checklist.md`, especialmente permisos reales, copias de seguridad, recuperación de inventarios y cualquier proveedor externo que vaya a instalar.

Una build correcta no sustituye la prueba en el servidor real del operador. SourceAdmin no se declara superior a UniversalAdmin, LibertyBans o LiteBans sin pruebas comparables de las capacidades que sí pertenecen al alcance de un solo servidor.
