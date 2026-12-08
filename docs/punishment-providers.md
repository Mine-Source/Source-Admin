# Integraciones de proveedores de sanciones

> Alcance: SourceAdmin 1.1.0-rc.1. Las sanciones pertenecen a plugins especializados; SourceAdmin no mantiene un motor nativo ni una base de datos paralela de sanciones.

## Filosofía y autoridad

- LiteBans, AdvancedBan, LibertyBans u otro proveedor conservan sus comandos, enforcement, almacenamiento, expiración, historial y reglas.
- SourceAdmin no sustituye esos productos ni escribe en tablas privadas.
- Si no existe un adaptador compatible, la integración de sanciones queda indisponible. Reportes, HelpOP, staff, auditoría y los demás módulos siguen funcionando.
- La detección de un plugin por nombre no demuestra compatibilidad. Solo se habilita un adaptador cuando su API pública y versión están verificadas.
- Los comandos globales `/ban`, `/mute`, `/kick`, `/warn` y sus variantes pertenecen al proveedor especializado. SourceAdmin no los registra ni compite por esos alias.

## Estado de los adaptadores

| Proveedor | Estado |
| --- | --- |
| LiteBans API 0.6.1 | Adaptador opcional disponible; requiere aceptación manual de la versión instalada |
| AdvancedBan | Detectado, adaptador pendiente |
| LibertyBans | Detectado, adaptador pendiente |
| Otros proveedores | Requieren addon/adaptador explícito y contrato verificable |

LiteBans debe ser el único proveedor conocido activo para habilitar el adaptador actual. Si hay varios proveedores, si falta la API o si la versión no es compatible, SourceAdmin no selecciona uno arbitrariamente.

## LiteBans adapter

Cuando LiteBans es el único proveedor detectado y su API pública está disponible, SourceAdmin puede ofrecer una interfaz administrativa opcional:

- Lecturas por la API pública fuera del hilo principal.
- Mutaciones mediante comandos namespaced oficiales ejecutados por consola.
- Verificación posterior de la operación mediante la API pública.
- Historial consultado desde la API/base de datos documentada por LiteBans.
- Sin escrituras directas de SourceAdmin en las tablas de LiteBans.
- Sin registro de alias globales de sanciones por parte de SourceAdmin.

LiteBans conserva la autoridad de enforcement y datos. La interfaz SourceAdmin solo se habilita si el módulo `punishments` está activado explícitamente en `modules.yml`; permanece desactivada por defecto.

Antes de activar el módulo en producción, validar en staging la versión exacta de LiteBans, sintaxis de comandos, targeting por UUID, permisos de consola, disponibilidad de API y esquema de historial. Si una operación no puede verificarse, debe fallar de forma explícita; nunca debe escribir o cambiar a un backend nativo alternativo.

## Integración opcional con SourceChat

SourceAdmin no depende de SourceChat, no importa sus clases y no comparte su almacenamiento. El permiso marcador `sourceadmin.muted` es una señal opcional que SourceChat puede consumir si está instalado; no es requisito para el arranque ni para el funcionamiento de SourceAdmin.

LiteBans sigue siendo responsable de aplicar sus propios mutes. La señal no garantiza sincronizar en tiempo real sanciones que un administrador aplique directamente desde comandos externos de LiteBans para jugadores que ya están conectados. La ausencia de SourceChat no cambia el comportamiento del adaptador LiteBans ni de otros módulos.

## API pública y futuros adaptadores

La API pública v1 actual es una API de addons con lifecycle, registro y consulta de módulos. No publica `PunishmentBackend`, repositorios internos ni un SPI para sustituir proveedores.

Un futuro SPI público debe ser independiente del modelo interno actual y versionarse explícitamente. Como mínimo debe definir capacidades verificables, operaciones asíncronas, errores tipados, eventos/caché, compatibilidad de versiones y lifecycle seguro. No se debe prometer soporte universal a proveedores sin API pública o comandos oficiales documentados.
