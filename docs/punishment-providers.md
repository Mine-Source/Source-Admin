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

El adaptador está fijado a **AdvancedBan 2.3.0**. Comprueba sus clases en el classloader del propio plugin y usa su manager y sus métodos de ciclo de vida; SourceAdmin no consulta ni modifica directamente su base de datos. Se exige aceptación exacta porque AdvancedBan ha realizado cambios estructurales en su API entre versiones.

AdvancedBan guarda el operador por nombre, no por UUID. Su API de borrado tampoco ofrece un campo para motivo de revocación. SourceAdmin conserva la acción y el motivo en su propia auditoría, pero no inventa metadatos en el historial del proveedor. AdvancedBan sigue controlando expiración y enforcement.

## LibertyBans

El adaptador usa la API pública **1.1.4** para leer sanciones, historiales y recuentos. Las mutaciones se envían al comando raíz namespaced de LibertyBans con el remitente original. Así se conservan sus permisos base, permisos por tipo, permisos de duración y exenciones; la API de creación directa no recibe un remitente y no se utiliza para eludir esas comprobaciones.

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

## Comandos configurables

Los alias de ejecución se pueden editar desde la GUI del proveedor (permiso `sourceadmin.punishments.configure`) y también desde `punishments.yml` bajo `provider-commands`. Hay una clave por acción y proveedor:
- LiteBans: comandos namespaced separados para ban/tempban/unban/mute/tempmute/unmute/kick/warn.
- AdvancedBan: acciones que recibe su CommandManager (ban/tempban/unban/mute/tempmute/unmute/kick/warn).
- LibertyBans: ruta namespaced y subcomando para cada acción.

Solo se permiten tokens del proveedor correcto: LiteBans debe permanecer en el namespace `litebans:`, LibertyBans en `libertybans:`, y AdvancedBan usa identificadores de acción de su CommandManager. Se rechazan comandos arbitrarios, argumentos, separadores y placeholders ejecutables. SourceAdmin sigue generando UUID/objetivo, duración, remitente y motivo mediante su adaptador. Cambiar un alias no altera el proveedor autoritativo ni evita sus permisos y exenciones. Si un proveedor cambia su sintaxis, actualiza el mapping correspondiente en `punishments.yml`.


## Evidencia de integración automatizada

En Paper 1.21.11 build 132 / Java 21, los probes reales de CI aprobaron LuckPerms 5.5.95, AdvancedBan 2.3.0 y LibertyBans 1.1.4. El smoke independiente y el soak de 15 minutos también pasaron.

**LiteBans 2.19.0 permanece pendiente de prueba real.** El job opcional se omitió porque no están configurados el repositorio privado de assets y su token de solo lectura; el stub de API ausente solo valida el comportamiento fail-closed y no demuestra compatibilidad funcional con LiteBans. Consulta `docs/litebans-ci-setup.md` para habilitar el job sin publicar el JAR comprado.

Las pruebas CI no sustituyen staging con la configuración exacta del servidor ni la aceptación manual del operador.