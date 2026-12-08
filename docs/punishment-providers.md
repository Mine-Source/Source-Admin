# Integraciones de proveedores de sanciones

> Alcance: SourceAdmin 1.1.0-rc.1. Un único servidor Paper 1.21.11 / Java 21.

## Filosofía y autoridad

- LiteBans, AdvancedBan y LibertyBans conservan almacenamiento, enforcement, expiración y mensajes dirigidos al jugador.
- SourceAdmin no crea una base paralela, no escribe SQL en tablas privadas y no registra aliases globales `/ban`, `/mute`, `/kick` o `/warn`.
- Se requiere exactamente un proveedor conocido habilitado. Si hay dos o más, la interfaz de sanciones se desactiva para evitar elegir uno arbitrariamente.
- Detectar un plugin no demuestra compatibilidad. Cada adaptador exige API disponible y aceptación manual de la versión exacta instalada en `punishments.yml`.
- Los cambios de proveedor y de versión se aplican al reiniciar. `/admin reload` no puede cambiar la autoridad de sanciones.
- Si el proveedor falla, la acción falla cerrada. No existe fallback local ni conmutación automática.

## Adaptadores

| Proveedor | Compatibilidad | Interfaz | Estado |
| --- | --- | --- | --- |
| LiteBans | API 0.6.1 + versión exacta aceptada | API pública y comandos namespaced | Integrado |
| AdvancedBan | 2.3.0 exacta | Manager y ciclo de vida del plugin por classloader aislado | Integrado con compatibilidad fijada |
| LibertyBans | API 1.1.4 + versión exacta aceptada | API pública oficial | Integrado |

Solo se habilita el proveedor que sea el único proveedor conocido activo.

## Aceptación de versión

Configura únicamente la clave del proveedor instalado:
- `provider-acceptance.litebans-version`
- `provider-acceptance.advancedban-version`
- `provider-acceptance.libertybans-version`

Todas vienen vacías. Valida primero en staging y copia la versión exacta, sin comodines ni rangos. Cualquier actualización invalida la aceptación.

## AdvancedBan

El adaptador está fijado a **AdvancedBan 2.3.0**. Las mutaciones pasan por el CommandManager del propio AdvancedBan, de modo que se conservan sus comprobaciones de permisos, exenciones, duplicados y límites de duración. El manager del proveedor se usa para leer historial y verificar el resultado; SourceAdmin no consulta ni modifica directamente su base de datos. Se exige aceptación exacta porque AdvancedBan ha realizado cambios estructurales en su API entre versiones.

AdvancedBan guarda el operador por nombre, no por UUID. Su API de borrado tampoco ofrece un campo para motivo de revocación. SourceAdmin conserva la acción y el motivo en su propia auditoría, pero no inventa metadatos en el historial del proveedor. AdvancedBan sigue controlando expiración y enforcement.

## LibertyBans

El adaptador usa la API pública **1.1.4**:
- Creación mediante `PunishmentDrafter`.
- Lectura e historial mediante `PunishmentSelector`.
- Revocación mediante `PunishmentRevoker`.
- Operador atribuido al UUID del staff cuando la acción la realiza un jugador; consola cuando procede.

La API pública no expone los metadatos de revocación que requiere el modelo actual de SourceAdmin. El historial muestra el estado activo/inactivo/expirado sin fabricar autor o fecha de revocación. No se escriben tablas de LibertyBans ni se implementa expiración propia.

## LiteBans

El adaptador LiteBans conserva su API pública y comandos namespaced. Solo se registra cuando LiteBans es el único proveedor conocido, la API está presente y el propietario acepta la versión exacta. Las lecturas se ejecutan fuera del hilo principal; las mutaciones usan comandos namespaced del proveedor en el hilo del servidor y se verifican mediante la API. No hay escrituras directas en sus tablas.

## Límites de esta versión

- La compatibilidad de SourceAdmin se valida para un único servidor Paper. No se configura ni prueba sincronización de proxy/red.
- La GUI no expone IP bans/mutes, detección de alts, edición, purga ni rollback masivo.
- Kick requiere jugador conectado.
- Los proveedores conservan permisos, exenciones, layouts, plantillas y reglas. SourceAdmin no reemplaza su configuración.
- Sin proveedor compatible, reportes, HelpOP, sugerencias, staff, auditoría y los demás módulos siguen funcionando.

## Independencia de SourceChat

SourceAdmin no importa clases de SourceChat, no registra permisos puente, no comparte almacenamiento y no necesita que esté instalado.
