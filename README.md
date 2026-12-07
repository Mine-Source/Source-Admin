# SourceAdmin

**ES** · [English below](#english)

Sistema de administración **GUI-first** para servidores **Paper 1.21.11** (Java 21). Un solo servidor, sin dependencias
obligatorias: WorldGuard, WorldEdit, LuckPerms y PlaceholderAPI son opcionales.

## Funciones
- **Jugadores y herramientas:** menú de jugador, perfil offline, curar, alimentar, matar, vaciar inventario (con snapshot), gamemode,
  vuelo, modo dios, velocidades, salud máxima, salto, daño de ataque (desactivado por defecto), experiencia, efectos,
  teletransportes con historial, top, spawn, cabezas, yunque / mesa de encantamientos / mesa de crafteo virtuales, ender chest,
  `/invsee` y `/endersee`, editor de objetos, reparar, generador de mobs, gestor de entidades, creador de armaduras,
  snapshots de inventario (restauración de un solo uso), notas internas.
- **Sanciones:** ban, tempban, mute, tempmute, kick, warn, unban, unmute, historial, reincidencias, expiración persistente.
- **Staff:** modo staff (guarda y restaura inventario, posición y gamemode, incluso tras caída), vanish, freeze, chat de staff.
- **Moderación:** anti-publicidad, filtro de palabras, anti-flood, anti-mayúsculas, mensajes repetidos, anti-spam.
- **Comunidad:** Reportes, HelpOP (conversación privada) y Sugerencias (votaciones), con notificaciones al entrar.
- **Mundos y servidor:** mundos, hora, clima, dificultad, PvP, límites de aparición, gamerules, whitelist, operadores,
  anuncios, mantenimiento, reinicio/apagado con cuenta atrás, rendimiento (TPS/MSPT/memoria), centro de comandos.
- **Integraciones opcionales:** regiones de WorldGuard (con selección de WorldEdit), gestor de LuckPerms, expansión de PlaceholderAPI.
- **Auditoría:** registro de todas las acciones, con búsqueda, filtros, paginación real y exportación CSV.
- Multilenguaje `es_ES` / `en_US` por jugador, sonidos, menús e iconos totalmente configurables.

Documentación: `docs/commands.md`, `docs/permissions.md`, `docs/configuration.md`.

## Publicar en GitHub (compilación y release automáticos)
1. Crea un repositorio y sube **todo** el contenido de esta carpeta (incluida `.github/`).
2. Cada `push` a `main`/`master` compila y publica un **pre-release `build-N`** con el JAR.
3. Versión oficial: `git tag v1.0.0 && git push origin v1.0.0` → release con `SourceAdmin-1.0.0.jar`.
4. Si no se crea el release: *Settings → Actions → General → Workflow permissions → Read and write*.

> El código se escribió y revisó a mano, **sin compilar**. El primer build de GitHub Actions es la primera compilación real:
> si falla, el log indica la línea exacta.

## Límites reales
- Solo SQLite (la capa de repositorios está lista para MySQL/MariaDB, no implementado). Copias de seguridad solo al iniciar.
- Los inventarios de jugadores **desconectados** nunca se modifican (no existe una forma segura y compatible); `/invsee` y `/endersee` solo online.
- Solo se pueden sancionar jugadores que hayan entrado alguna vez (su UUID debe existir en la base de datos).
- No incluidos: plantillas de objetos, clonado de objetos, edición de atributos de objetos, carga/descarga de mundos, historial propio de LuckPerms (usa `/lp log`;
  los cambios hechos desde SourceAdmin quedan en la auditoría), integración con Vault (ninguna función usa economía) ni con profilers.
- El estado actual de los gamerules no se muestra (cambiaron de API en 1.21.11); se aplican con el comando `/gamerule` desde una lista blanca en `server.yml`.
- Flags de WorldGuard: solo flags de estado (permitir/denegar). Las flags no disponibles en tu versión se omiten. Una selección no cúbica se convierte en su caja envolvente.
- Los límites de aparición por mundo y las velocidades se aplican en caliente; los límites de aparición se pierden al reiniciar (Bukkit no los guarda).
- El reinicio requiere un script de inicio que relance el servidor. Los filtros de moderación se configuran en `moderation.yml` (el menú es de solo lectura).
- Compatibilidad objetivo y probada en diseño: Paper 1.21.11. No se promete Spigot.

---

## English

**GUI-first** administration for **Paper 1.21.11** (Java 21), single server, no mandatory dependencies
(WorldGuard, WorldEdit, LuckPerms and PlaceholderAPI are optional).

**Features:** player management and tools (inventories with snapshots, attributes, effects, teleports, virtual containers, item editor,
mob/entity tools), punishments with persistent expiry, staff mode/vanish/freeze/staff chat, chat moderation, reports + HelpOP + suggestions,
world and server control (maintenance, countdown restart, performance, command center), optional WorldGuard region manager, LuckPerms manager and
PlaceholderAPI expansion, full audit log with real pagination and CSV export, per-player es_ES/en_US, configurable menus, icons and sounds.

**Releases:** every push to `main`/`master` publishes a pre-release `build-N` with the JAR; pushing a tag `vX.Y.Z` publishes an official release
(enable *Read and write permissions* for workflows if needed).

> The code was written and reviewed by hand and **never compiled by its author**; the first GitHub Actions run is the first real compilation.

**Real limitations:** SQLite only (MySQL ready at repository level, not implemented), startup backups only, offline inventories are never modified,
only players who joined before can be punished, item templates/cloning/item attribute editing and world load/unload are not included, game rule state is not displayed
(API changed in 1.21.11; rules are applied via a whitelisted `/gamerule`), WorldGuard state flags only, restart needs a relaunch script, Vault is not used
(no economy features), moderation filters are configured in YAML (the menu is read-only).
