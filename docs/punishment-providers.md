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
| LiteBans API 0.6.1 | Adaptador opcional; bloqueado hasta aceptar manualmente la versión exacta instalada en `punishments.yml` |
| AdvancedBan | Detectado, adaptador pendiente |
| LibertyBans | Detectado, adaptador pendiente |
| Otros proveedores | Requieren addon/adaptador explícito y contrato verificable |

LiteBans debe ser el único proveedor conocido activo para habilitar el adaptador actual. Si hay varios proveedores, si falta la API o si la versión no es compatible, SourceAdmin no selecciona uno arbitrariamente.

## LiteBans adapter

El adaptador solo se registra cuando LiteBans es el único proveedor conocido activo, su API pública está presente y `provider-acceptance.litebans-version` coincide exactamente con `getPluginMeta().getVersion()` de la instalación. La clave viene vacía por defecto. No se aceptan comodines, rangos ni aproximaciones. Tras probar una versión concreta en staging, el propietario debe copiar su versión exacta en `punishments.yml` y activar `modules.punishments` explícitamente.

- Lecturas por la API pública fuera del hilo principal.
- Mutaciones mediante comandos namespaced oficiales ejecutados por consola.
- Verificación posterior de la operación mediante la API pública.
- Historial consultado desde la API/base de datos documentada por LiteBans.
- Sin escrituras directas de SourceAdmin en las tablas de LiteBans.
- Sin registro de alias globales de sanciones por parte de SourceAdmin.

LiteBans conserva la autoridad de enforcement y datos. La interfaz SourceAdmin solo se habilita si el módulo `punishments` está activado explícitamente en `modules.yml`; permanece desactivada por defecto.

Antes de activar el módulo en producción, validar en staging la versión exacta de LiteBans, sintaxis de comandos, targeting por UUID, permisos de consola, disponibilidad de API y esquema de historial. Cambiar o actualizar LiteBans invalida la aceptación hasta que el propietario acepte manualmente la nueva versión exacta. Si una operación no puede verificarse, debe fallar de forma explícita; nunca debe escribir o cambiar a un backend nativo alternativo.

## Independencia de SourceChat

SourceAdmin no importa clases de SourceChat, no registra permisos puente, no comparte su almacenamiento y no necesita que esté instalado. Su canal de staff y sus flujos administrativos funcionan de manera autónoma. Si se desea una integración futura, deberá implementarse como addon opcional mediante contrato público y sin cambiar el comportamiento standalone.

## API pública y futuros adaptadores

La API pública v1 actual es una API de addons con lifecycle, registro y consulta de módulos. No publica `PunishmentBackend`, repositorios internos ni un SPI para sustituir proveedores.

Un futuro SPI público debe ser independiente del modelo interno actual y versionarse explícitamente. Como mínimo debe definir capacidades verificables, operaciones asíncronas, errores tipados, eventos/caché, compatibilidad de versiones y lifecycle seguro. No se debe prometer soporte universal a proveedores sin API pública o comandos oficiales documentados.
