# Contrato de proveedores de sanciones

> Estado: contrato interno experimental de sanciones de SourceAdmin 1.1.0-rc.1. La API pública v1 de addons ya existe, pero este contrato de backend de sanciones todavía no forma parte de ella y no puede implementarse desde terceros.

SourceAdmin separa el servicio de sanciones de su almacenamiento. El contrato `PunishmentBackend` permite sustituir el backend SQLite sin cambiar los comandos, la GUI, las notificaciones ni las comprobaciones de login.

## Implementación actual

- `PunishmentRepository` implementa `PunishmentBackend` usando SQLite.
- SQLite sigue siendo la autoridad de datos cuando no hay un proveedor especializado instalado.
- Si SourceAdmin detecta LiteBans, AdvancedBan o LibertyBans, desactiva su módulo nativo y sus handlers para evitar una segunda autoridad y conflictos de comandos.
- Esa detección es solo una protección. No importa ni modifica datos del proveedor externo y no conecta todavía la GUI de SourceAdmin con él.

## Capacidades declaradas por proveedor

| Capacidad | SQLite nativo | LiteBans adapter |
|---|---:|---:|
| Sanciones por UUID | Sí | Sí |
| Sanciones por IP | No | No |
| Detección de cuentas alternativas | No | No |
| Historial | Sí | Sí |
| Metadatos completos de revocación | Sí | No garantizado |
| Sincronización multi-instancia garantizada por SourceAdmin | No | No |
| El proveedor externo aplica kick/mute/ban | No | Sí |
| Puente global con SourceChat | Sí | Sí |

Estas capacidades también se consultan desde `SourceAdminApi.punishmentCapabilities()`. Un valor `false` significa no soportado o no garantizado; nunca debe inferirse compatibilidad por la mera presencia de un proveedor.

## Contrato

Paquete: `com.sourceadmin.modules.punishments`

Interfaz: `PunishmentBackend`

| Método | Responsabilidad |
| --- | --- |
| `providerId()` | Identificador estable y no vacío del backend |
| `createExclusive(punishment, now)` | Crear BAN/MUTE solo si no existe otra sanción efectiva del mismo tipo para el jugador; la comprobación y escritura deben ser atómicas |
| `record(punishment)` | Registrar KICK/WARN como eventos históricos |
| `findEffective(uuid, type, now)` | Obtener la sanción activa y no expirada |
| `revoke(uuid, type, actor, reason, now)` | Revocar una sanción y conservar quién/cuándo/por qué |
| `history(uuid, limit)` | Historial más reciente primero, limitado al máximo solicitado |
| `count(uuid, type)` | Número total de registros del tipo para ese UUID |
| `expireDue(now)` | Marcar como inactivas las sanciones temporales vencidas sin registrarlas como revocadas |

## Reglas obligatorias para un futuro adaptador

1. **La autoridad de datos es el proveedor.** No copiar sanciones a una tabla paralela ni escribir directamente en tablas privadas de otro plugin.
2. **Todo acceso externo debe ser asíncrono.** Cada operación devuelve `CompletableFuture`; nunca bloquear el hilo principal.
3. **Fail closed en login.** La comprobación de BAN se realiza en el hilo asíncrono de pre-login. Errores del proveedor deben completar excepcionalmente y provocar denegación segura, nunca interpretarse como "sin sanción".
4. **Exclusividad real.** La creación de BAN/MUTE debe impedir carreras y sanciones duplicadas según las reglas del proveedor.
5. **Historial íntegro.** No perder actor, razón, fecha, expiración ni datos de revocación. Los vencimientos naturales no son revocaciones administrativas.
6. **Eventos/caché coherentes.** Si el proveedor ofrece eventos públicos, invalidar/actualizar la caché de mute cuando se aplique o revoque una sanción.
7. **Compatibilidad explícita.** Comprobar la versión/API disponible y declarar capacidades; no usar reflexión sobre clases internas ni asumir esquemas SQL.
8. **Desactivación segura.** Al deshabilitar el adaptador, cancelar tareas, retirar listeners y no dejar la caché con permisos de mute obsoletos.

## Integración de mute global con SourceChat

Cuando el proveedor nativo de SourceAdmin está activo, los jugadores con un mute efectivo reciben temporalmente el permiso interno `sourceadmin.muted`. SourceAdmin lo aplica al entrar/aplicar el mute y lo retira al revocar, expirar, desconectar o deshabilitar el módulo. No lo concedas manualmente ni lo incluyas en grupos.

SourceChat consulta ese marcador en chat público, mensajes privados, conversaciones y SourceMail (incluidas las rutas de envío por API para remitentes conectados). El bloqueo de comandos sigue siendo una segunda barrera, no la única. El mute local `/chatmute` de SourceChat sigue siendo independiente.

El puente de mute global funciona con el backend nativo y con LiteBans para las sanciones creadas o revocadas desde SourceAdmin. Las sanciones aplicadas directamente con comandos externos de LiteBans no garantizan una actualización en vivo del marcador `sourceadmin.muted` para jugadores que ya están conectados; LiteBans conserva su propio enforcement. AdvancedBan y LibertyBans siguen protegidos contra doble autoridad, pero todavía no publican su estado de mute al marcador interno de SourceChat.

## Modelo de datos compartido

El modelo `Punishment` usa:

- Tiempos UTC como epoch milliseconds.
- `expiresAt = null` para sanción permanente.
- `active` para el estado efectivo almacenado por el proveedor.
- `revokedAt`, `revokedBy` y `revokeReason` para revocaciones explícitas.
- Tipos actuales: `BAN`, `MUTE`, `KICK`, `WARN`.

El contrato de backend de sanciones permanece interno. La API pública v1 actual solo ofrece lifecycle de addons y estado de módulos; no expone ni permite sustituir proveedores de sanciones. Ese contrato requiere versionado, capacidades declaradas y pruebas de compatibilidad antes de abrirlo a terceros.


## LiteBans adapter (0.6.1)

When LiteBans is the only detected external punishment provider, SourceAdmin selects its optional public API adapter. LiteBans remains the authoritative store: reads use `litebans.api.Database` off the server thread, while writes are routed through LiteBans' namespaced console commands on the server thread. SourceAdmin never writes directly to LiteBans tables. Its own SQLite punishment repository is not used in this mode.

The adapter supports UUID bans, temporary bans, mutes, temporary mutes, unban, unmute, kick, warn, active login checks, punishment history and counts. LiteBans owns expiration; SourceAdmin does not run expiry mutations against its database. The API dependency is compile-time provided and is not shaded into SourceAdmin.

AdvancedBan and LibertyBans remain guarded but not adapted. Do not enable more than one external punishment provider. Validate LiteBans command syntax, permissions, API visibility and the exact LiteBans build on a staging server before production.


### Adapter validation boundary

The LiteBans adapter is compiled against the official `litebans:api:0.6.1` artifact and does not package that API. Database access is performed asynchronously through `Database.get()`; no LiteBans tables are modified directly. Mutations are dispatched through namespaced LiteBans commands on the Bukkit main thread and checked against the public API afterward.

Before enabling this adapter on a live server, validate the exact LiteBans release's command flags, UUID targeting, console permission behavior and history-table schema on a staging copy. If any API call or SQL query fails, the adapter completes exceptionally rather than falling back to SourceAdmin's independent SQLite sanction store.


LiteBans player feedback is not duplicated by SourceAdmin: the provider owns kick/ban/mute/warn delivery and chat cancellation. SourceAdmin retains its own staff/audit/Discord feedback and publishes the temporary `sourceadmin.muted` permission marker so SourceChat can enforce the shared ecosystem mute state.


SourceAdmin also verifies that the LiteBans public API class is visible through the enabled plugin dependency classloader before enabling its adapter. If the provider is a stub, damaged installation or incompatible build without the API, SourceAdmin keeps native punishments disabled and does not attempt to load the adapter. This prevents a missing optional API from crashing plugin startup or silently switching sanction databases.
