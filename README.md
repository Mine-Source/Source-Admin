# SourceAdmin

**Versión de preproducción:** `1.1.0-rc.1`  
**ES** · [English below](#english)

Administración avanzada y gestión de staff para **Paper 1.21.11 / Java 21**. SourceAdmin concentra las herramientas del equipo administrativo: perfiles y herramientas de gestión de jugadores, staff mode, vanish, freeze, reportes, HelpOP, sugerencias, notas internas y auditoría.

## Límites del ecosistema Source

SourceAdmin no sustituye ni duplica los dominios de los demás plugins:

- **SourceEconomy:** no incluye economía, saldos, pagos, tiendas ni comandos Vault de dinero.
- **SourceWarp:** no administra warps, homes, RTP ni el sistema de spawn del servidor.
- **SourceChat:** es propietario del chat público, canales, formato y cosméticos sociales. SourceAdmin no depende de SourceChat ni accede a sus clases o almacenamiento. Su staff chat, HelpOP y reportes son funciones propias e independientes.
- **SourceCosmetic:** no incluye cosméticos, mascotas, partículas, emotes ni efectos visuales de jugador.
- **SourceGames:** no incluye minijuegos, eventos ni recompensas de juegos.
- **SourceCore:** es propietario de Essentials, Protection y Performance. SourceAdmin no duplica esas funciones ni incluye gestión de regiones, teletransporte al spawn o edición del spawn; esos dominios pertenecen a SourceCore/SourceWarp. El módulo `world` permanece desactivado por defecto.

## Funcionalidades

- **Administración de jugadores:** ficha, herramientas administrativas, inventarios online, snapshots, notas, efectos, experiencia y herramientas de objetos disponibles en el código.
- **Integración de sanciones:** interfaz administrativa opcional para LiteBans, AdvancedBan 2.3.0 y LibertyBans 1.1.4. Solo se habilita un proveedor a la vez, con aceptación manual de su versión exacta. Cada proveedor conserva comandos, enforcement, persistencia y expiración; SourceAdmin no mantiene un sistema nativo ni registra comandos `/ban`, `/mute`, `/kick` o `/warn`.
- **Staff:** modo staff con persistencia, vanish, freeze y staff chat.
- **Comunidad:** reportes, HelpOP y sugerencias con almacenamiento persistente.
- **Servidor:** mantenimiento, whitelist, operadores, anuncios, apagado/reinicio con cuenta atrás y centro de comandos configurado.
- **Auditoría:** registro persistente de acciones administrativas con búsqueda/exportación.
- **Integraciones opcionales:** LuckPerms, PlaceholderAPI y notificaciones salientes de Discord mediante webhook.
- **Idiomas:** español e inglés; menús, iconos y sonidos configurables.

Consulta `docs/architecture.md`, `docs/commands.md`, `docs/permissions.md`, `docs/configuration.md`, `docs/discord-webhooks.md` y `docs/punishment-providers.md` para los detalles vigentes. La comparación técnica y los objetivos frente a los proyectos administrativos de referencia están en `docs/competitive-target.md`. Usa `docs/preproduction-checklist.md` como puerta de validación antes de producción.

## Licencia

SourceAdmin se distribuye bajo **GNU AGPL v3 o posterior** para cubrir la integración opcional con la API de LibertyBans. Los plugins proveedores siguen siendo dependencias separadas y no se incluyen dentro del JAR de SourceAdmin.

## Requisitos e instalación

- Paper **1.21.11** y Java **21**.
- Para compilar: JDK **21 o superior** y Maven **3.9.6 o superior** (comprobado por Maven Enforcer).
- SQLite se carga mediante la sección `libraries` de `plugin.yml`.
- LuckPerms y PlaceholderAPI son opcionales.
- Para preproducción individual, descarga el artifact de la última ejecución **Build** exitosa en GitHub Actions. Para validar el funcionamiento independiente, descarga el artifact `SourceAdmin-Preproduction-1.1.0-rc.1` de una ejecución exitosa de **SourceAdmin standalone integration**: contiene SourceAdmin, SHA-256, manifiesto y checklist. Para una versión estable etiquetada, descarga el JAR de GitHub Releases. Colócalo en `plugins/`, inicia el servidor para generar la configuración y haz una copia de seguridad antes de actualizar.

## Compilación y publicación

- Push a `main`/`master` y pull requests: compilan y guardan el JAR como artifact. **No crean releases.**
- Una etiqueta `vX.Y.Z` ejecuta el workflow de publicación. La versión debe coincidir con `pom.xml`; si no coincide o falla la compilación, no se publica.
- Para publicar una versión estable, actualiza `pom.xml` a `X.Y.Z` y publica la etiqueta coincidente `vX.Y.Z`. La versión `1.1.0-rc.1` es solo de preproducción.
- La publicación utiliza el `GITHUB_TOKEN` del workflow con permiso `contents: write`; no requiere un token personal.

## Limitaciones conocidas

- Persistencia SQLite; no se implementa MySQL/MariaDB.
- SourceAdmin no implementa sanciones propias ni sustituye a los proveedores. LiteBans, AdvancedBan 2.3.0 y LibertyBans 1.1.4 tienen adaptadores opcionales; se requiere exactamente un proveedor activo, API disponible y aceptación manual de la versión exacta en `punishments.yml`. Las actualizaciones invalidan la aceptación. Otros proveedores no están soportados. Si no hay proveedor compatible, SourceAdmin sigue funcionando sin la interfaz de sanciones.
- Discord ofrece notificaciones webhook salientes; no incluye bot, comandos interactivos ni panel web.
- La compatibilidad objetivo es Paper 1.21.11; Folia no está soportado.
- Los inventarios de jugadores desconectados no se modifican.
- Las sanciones requieren que SourceAdmin conozca el UUID del jugador.
- Plantillas/clonado avanzado de objetos, edición completa de atributos, carga/descarga de mundos, integración de economía Vault y herramientas de profiling no forman parte de la versión.
- El módulo `world` permanece desactivado por defecto. La gestión de regiones, protección y spawn no forma parte de SourceAdmin.
- El reinicio del proceso requiere que el sistema de inicio del servidor vuelva a levantarlo.

---

## English

Advanced administration and staff management for **Paper 1.21.11 / Java 21**. SourceAdmin owns staff workflows: player administration, staff mode, vanish, freeze, reports, HelpOP, suggestions, internal notes and audit logging.

### Source ecosystem boundaries

SourceAdmin deliberately leaves these domains to their owners: economy/Vault money (SourceEconomy); warps, homes, RTP and spawn (SourceWarp); chat formatting, public channels, filters and moderation (SourceChat); cosmetics, pets and emotes (SourceCosmetic); minigames and events (SourceGames); and Essentials, Protection and Performance (SourceCore). SourceAdmin retains HelpOP/report workflows and private staff-only communication; it does not own a punishment engine. Region protection and spawn ownership are excluded; the optional world-control module is disabled by default.

### Features

Player administration tools, staff mode/vanish/freeze/staff chat, reports/HelpOP/suggestions, internal notes, server administration, audit logs, configurable menus/icons/sounds, Spanish and English messages, optional LuckPerms/PlaceholderAPI integrations, optional LiteBans, AdvancedBan 2.3.0 and LibertyBans 1.1.4 management adapters (one provider at a time), and outbound Discord webhook notifications.

### Licensing

SourceAdmin is distributed under **GNU AGPL v3 or later** to cover the optional LibertyBans API integration. Provider plugins remain separate dependencies and are not bundled into SourceAdmin.

### Requirements and installation

Paper **1.21.11**, Java **21**. SQLite is loaded through `plugin.yml`; LuckPerms and PlaceholderAPI are optional. For standalone pre-production, download the `SourceAdmin-Preproduction-1.1.0-rc.1` artifact from a successful `SourceAdmin standalone integration` run; for a tagged release, download the JAR from GitHub Releases and place it in `plugins/`.


### GitHub Actions

Pushes and pull requests build the JAR and upload it as an artifact; they do not publish releases. Pushing a `vX.Y.Z` tag builds and publishes a GitHub Release only if the tag matches the Maven version and the build succeeds. For a stable release, set `pom.xml` to `X.Y.Z` and push the matching `vX.Y.Z` tag. `1.1.0-rc.1` is a preproduction version only.

### Known limitations

SQLite for SourceAdmin-owned data only; no native punishment store. Optional LiteBans, AdvancedBan 2.3.0 and LibertyBans 1.1.4 adapters require exact manual version acceptance and only one active provider; generic third-party providers are not supported; Discord is outbound-webhook-only (no bot or web panel); Paper 1.21.11 is the target (no Folia support); offline inventories are not modified; the optional LiteBans adapter requires a known UUID; advanced item templates/cloning/attribute editing, world loading/unloading, Vault economy and profiling integrations are not included. The world-control module is disabled by default; region protection and spawn ownership are excluded to preserve Source ecosystem boundaries. Server restart requires an external process supervisor/start script.
