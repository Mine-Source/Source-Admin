# SourceAdmin — checklist de preproducción

Esta lista es la puerta de aceptación manual antes de producción. CI demuestra compilación y flujos automatizados; no sustituye las pruebas en una copia del servidor real.

## Alcance e independencia

- [ ] Instalar SourceAdmin solo, sin SourceCore, SourceChat ni otros plugins Source; confirmar que arranca y sus funciones administrativas funcionan.
- [ ] Confirmar que SourceAdmin no registra ni reemplaza `/ban`, `/tempban`, `/unban`, `/mute`, `/tempmute`, `/unmute`, `/kick` ni `/warn`.
- [ ] Instalar SourceChat por separado y confirmar que no es necesario para iniciar, configurar ni utilizar SourceAdmin.
- [ ] Confirmar que no se requieren BungeeCord, Velocity, proxy, servicios externos ni almacenamiento compartido.
- [ ] Verificar que la ausencia o fallo de LuckPerms, PlaceholderAPI, Discord webhook o un proveedor de sanciones no deshabilita módulos administrativos ajenos.

## Entorno y almacenamiento

- [ ] Probar en Paper **1.21.11** y Java **21**, con copia completa del servidor y de `plugins/SourceAdmin/`.
- [ ] Confirmar que una instalación nueva crea archivos YAML, SQLite y copias de seguridad sin errores.
- [ ] Confirmar que las migraciones llegan a schema version **9** y son idempotentes.
- [ ] Confirmar que los registros antiguos de sanciones se conservan en `legacy_punishments` y que no queda una tabla activa `punishments` ni un backend nativo de sanciones.
- [ ] Reiniciar dos veces y comprobar que no se duplican registros ni backups fuera de la política de retención.
- [ ] Verificar que SQLite y las tareas asíncronas no bloquean el hilo principal.
- [ ] Confirmar que los módulos pueden activarse/desactivarse individualmente y que reload no duplica listeners, tareas o registros de servicio.

## Permisos y límites

- [ ] Un operador con `sourceadmin.admin` puede utilizar herramientas administrativas ordinarias, pero no recibe `sourceadmin.permissions.escalate` ni `sourceadmin.permissions.self`.
- [ ] Probar permisos separados de inspección y edición de inventario/ender chest.
- [ ] Confirmar que el módulo de permisos queda no disponible sin LuckPerms y que el resto del plugin continúa funcionando.
- [ ] Confirmar que SourceAdmin no ofrece economía, warps/homes/RTP/spawn, chat público, cosméticos, minijuegos, protección general ni profiling avanzado pertenecientes a otros productos Source.

## Staff y recuperación

- [ ] Entrar y salir de Staff Mode con inventario lleno, armadura, offhand, modo de juego, vuelo y ubicación no predeterminados.
- [ ] Confirmar restauración exacta de inventario, cuatro ranuras de armadura, offhand y estado original.
- [ ] Desconectar durante Staff Mode y comprobar recuperación segura al volver.
- [ ] Detener Paper abruptamente durante Staff Mode; confirmar que la recuperación ocurre antes de permitir movimiento, interacción o uso de inventario.
- [ ] Probar una fila de recuperación legacy y una fila con blobs separados de armadura/ranuras extra.
- [ ] Simular un fallo de almacenamiento durante entrada/salida/recuperación; no sobrescribir ni borrar una fila de recuperación no resuelta.
- [ ] Confirmar que el jugador permanece bloqueado o es desconectado de forma segura si no se puede garantizar la recuperación.
- [ ] Probar snapshots: escritura antes de limpiar, respaldo del inventario actual antes de restaurar, consumo único y rechazo de datos corruptos o UUID incorrectos.

## Administración y comunidad

- [ ] Probar perfil de jugador, herramientas, invsee/endersee, notas y permisos read-only/edit.
- [ ] Probar vanish, freeze, Staff Mode, staff chat y lista de staff con permisos distintos.
- [ ] Enviar reportes, asignarlos, añadir notas, resolverlos y notificar al reportante.
- [ ] Crear HelpOP, reclamar, responder y cerrar; comprobar que las respuestas privadas llegan solo a los participantes.
- [ ] Crear sugerencias, votar, comentar, cambiar estado y notificar al autor.
- [ ] Verificar cooldowns, límites de texto, duplicados, persistencia y permisos.
- [ ] Probar mantenimiento persistente a través de reinicios; jugadores sin bypass deben ser rechazados y el staff autorizado debe poder entrar.
- [ ] Probar whitelist, gestión de operadores, anuncios, centro de comandos y apagado/reinicio con el supervisor real del servidor.
- [ ] Buscar/exportar auditoría por actor, objetivo, acción y fecha; verificar neutralización de fórmulas en CSV.

## Integración opcional de sanciones

SourceAdmin no posee sanciones. El proveedor especializado conserva comandos, enforcement, persistencia, expiración e historial.

- [ ] Sin proveedor instalado: confirmar que SourceAdmin arranca normalmente, no registra el módulo de sanciones y mantiene disponibles todos los demás módulos.
- [ ] LiteBans: confirmar la versión exacta instalada y la API pública; dejar `provider-acceptance.litebans-version` vacío hasta completar pruebas en staging, y luego copiar literalmente la versión aceptada. Una actualización de LiteBans invalida la aceptación anterior. El módulo también debe activarse explícitamente en `modules.yml`.
- [ ] En staging, probar la GUI de LiteBans para ban/tempban/mute/tempmute/unban/unmute/kick/warn, historial, recuentos, UUID y motivos.
- [ ] Confirmar que LiteBans conserva autoridad completa, que sus comandos globales no son reemplazados y que SourceAdmin no escribe directamente en sus tablas.
- [ ] Simular API ausente/incompatible o error de proveedor; la integración debe permanecer indisponible sin cambiar a un backend nativo ni afectar otros módulos.
- [ ] AdvancedBan **2.3.0**: aceptar versión exacta en punishments.yml y probar ban/tempban, mute/tempmute, unban/unmute, kick, warn, permisos, exenciones, historial y persistencia tras reinicio.
- [ ] LibertyBans **1.1.4**: aceptar versión exacta en punishments.yml y probar ban/tempban, mute/tempmute, unban/unmute, kick, warn, permisos, exenciones, historial y persistencia tras reinicio.
- [ ] LiteBans: aceptar la versión exacta en punishments.yml y probar todas las acciones e historial.
- [ ] Confirmar que solo un proveedor conocido está activo; con dos o más, la interfaz de sanciones debe permanecer desactivada.
- [ ] Confirmar que la auditoría SourceAdmin conserva operador y motivo, sin inventar metadatos de revocación que los proveedores no exponen.
- [ ] Simular API ausente, versión no aceptada y error del proveedor: la integración debe fallar cerrada sin fallback nativo ni afectar otros módulos.
- [ ] No habilitar ningún adaptador en producción hasta validar el proveedor exacto en staging.

## Integraciones, GUI e idiomas

- [ ] Discord está desactivado por defecto; validar HTTPS-only, host permitido, límites, mention-safe, asincronía y ausencia de secretos en logs.
- [ ] Confirmar que ninguna URL/webhook se registra en logs.
- [ ] Probar todas las opciones visibles de las GUI con permisos concedidos y retirados; no debe haber botones inertes.
- [ ] Probar español e inglés, sonidos, confirmaciones, autocompletado y mensajes de error.
- [ ] Probar PlaceholderAPI con y sin el plugin instalado.
- [ ] Confirmar que SourceAdmin funciona igual con SourceChat presente o ausente.


## Centro de integraciones e inteligencia

- [ ] Confirmar que el Integration Hub distingue correctamente disponible, detectado sin adaptador, desactivado, ausente e incompatible.
- [ ] Verificar que las capacidades mostradas corresponden al adaptador real; un plugin detectado sin adaptador nunca debe aparecer como integrado.
- [ ] Probar LuckPerms con usuarios, grupos, herencias, tracks, nodos globales, contextuales y temporales.
- [ ] Intentar editar un grupo que contribuya a los permisos del propio administrador; debe bloquearse salvo permiso explícito de escalado.
- [ ] Confirmar que editar o eliminar nodos globales no elimina nodos contextuales ni temporales.
- [ ] Confirmar que la GUI marca como solo lectura los nodos contextuales/temporales y no permite alternarlos ni eliminarlos desde la vista global.
- [ ] Confirmar que la lista de herencias solo expone vínculos globales permanentes para modificación; herencias contextuales/temporales deben conservarse.
- [ ] Probar que la autorización para conceder nodos se evalúa en contexto global y no depende de un permiso temporal de mundo.
- [ ] No anunciar compatibilidad con otro plugin de permisos hasta tener un adaptador real, operaciones/capacidades declaradas y pruebas con su API pública.
- [ ] CoreProtect 25.0 / API v13: instalar el JAR oficial, validar detección reflectiva de la API, historial de bloques, entidades, contenedores y objetos.
- [ ] Arrancar SourceAdmin sin CoreProtect instalado y confirmar que no hay NoClassDefFoundError ni carga de clases opcionales.
- [ ] Probar la consulta CoreProtect por UUID con cambios de nombre; el historial debe reunir los nombres históricos devueltos por CoreProtect.
- [ ] Confirmar que todas las consultas CoreProtect se ejecutan fuera del hilo principal, están limitadas a 30 días y máximo 100 entradas mostradas.
- [ ] Confirmar que SourceAdmin no consulta ni modifica directamente la base de datos de CoreProtect y no muestra chat/comandos registrados.
- [ ] Confirmar que CoreProtect no ofrece rollback/restore desde SourceAdmin en esta versión; no debe aparecer ninguna acción destructiva no implementada.
- [ ] En el perfil del jugador, abrir historial de sanciones, reportes, notas y actividad CoreProtect; verificar UUID, objetivo y permisos.
- [ ] Desde un expediente de reporte, abrir la actividad CoreProtect del jugador correcto; confirmar que comentarios, asignación, estado y ubicación siguen intactos.
- [ ] Abrir Diagnóstico y verificar versión de Paper, Java, memoria, threads, SQLite, módulos, integraciones y capacidades.
- [ ] Simular API ausente, desactivada o incompatible; el módulo afectado debe quedar indisponible y el resto de SourceAdmin debe continuar funcionando.

## Poka-Yoke y operaciones críticas

- [ ] Reinicio, apagado, sanción, revocación, kill, clear, restore, eliminación de entidades y mantenimiento deben requerir dos confirmaciones.
- [ ] Retirar el permiso del operador entre la primera y segunda confirmación; la acción debe rechazarse.
- [ ] Confirmar que la acción crítica se ejecuta una sola vez aunque el usuario haga doble clic o repita el evento.
- [ ] Confirmar que las operaciones sencillas no reciben confirmaciones innecesarias.
- [ ] Intentar limpiar inventario cuando el snapshot falla; el inventario original debe permanecer intacto.
- [ ] Intentar restaurar un snapshot inválido o ya consumido; la operación debe rechazarse sin sobrescribir el estado actual.
- [ ] Verificar que mantenimiento y acciones de servidor dejan auditoría con actor, operación y resultado.

## Criterio de salida

- [ ] Build Java 21 / Maven verify y suite consolidada completadas.
- [ ] Smoke standalone Paper 1.21.11 completado sin SourceChat ni proveedor de sanciones.
- [ ] Smoke separado de selección fail-closed con proveedor de sanciones sin API completado.
- [ ] Hash SHA-256 del JAR del plugin verificado.
- [ ] Backup, permisos reales, migración y recuperación aceptados en staging.
- [ ] Prueba prolongada y carga representativa completadas antes de declarar producción.

Folia, dashboard web, bot de Discord y adaptadores universales de sanciones no forman parte de esta versión.


## Integración opcional con SourceGames

- [ ] Sin SourceGames instalado, SourceAdmin inicia y todas sus funciones nativas siguen disponibles.
- [ ] Con SourceGames instalado, mientras un jugador esté inscrito o en una partida, SourceAdmin bloquea cambios de estado/inventario que el snapshot del juego restauraría.
- [ ] Al salir de la inscripción o terminar/restaurar la partida, el marcador se retira y SourceAdmin vuelve a permitir las acciones.
- [ ] Reportes, notas, sanciones y consultas de historial siguen disponibles durante la partida.


## Evidencia automatizada CI — 12 de diciembre de 2026

La ejecución de integración de la rama `work/sourceadmin-notification-routing-final` (Paper 1.21.11 build 132, Java 21) terminó correctamente:

- `mvn clean verify`: 66 pruebas, 0 fallos, 0 errores, 0 omitidas.
- Smoke independiente de Paper: correcto; SourceAdmin funcionó sin SourceChat ni proveedor de sanciones. Clientes de prueba verificaron GUI, recuperación de Staff Mode, reportes, HelpOP, sugerencias, chat privado y persistencia SQLite tras reinicio.
- LuckPerms 5.5.95: probe de API real aprobado.
- AdvancedBan 2.3.0: integración real aprobada con jugadores staff/objetivo conectados.
- LibertyBans 1.1.4: integración real aprobada con jugadores staff/objetivo conectados.
- Soak automatizado de 15 minutos: cuatro clientes, 30 ciclos de escritura, 32 muestras TPS, 16 MSPT, 18 RSS y 54 heap. Pico RSS 1287.7 MiB y heap usado 582.3 MiB. Tras reinicio: 5 sugerencias, 1 reporte y 3 tickets HelpOP conservados.
- LiteBans 2.19.0: **pendiente**. El job real se omitió porque faltan `LITEBANS_ASSET_REPOSITORY` y el secreto `LITEBANS_ASSET_TOKEN`. El test stub de API ausente no cuenta como integración real.

Esta evidencia automatizada no marca como completadas las verificaciones manuales que siguen en las secciones anteriores. No se ha validado una configuración de producción exacta ni una prueba de varias horas/días.

## Evidencia automatizada CI — 13 de diciembre de 2026

La validación de staging se amplió para ejecutarse sin un servidor aportado por el operador. GitHub Actions crea una instancia desechable de Paper 1.21.11 y conecta cuatro clientes de protocolo Minecraft.

- [x] Se añadió una prueba SQLite de ciclo completo: generar backup con `VACUUM INTO`, comprobar `PRAGMA integrity_check`, abrir una base restaurada, verificar datos de auditoría y comprobar retención de copias.
- [x] Se añadió protección de downgrade: si la base de datos tiene un `schema_version` superior al soportado por el plugin, SourceAdmin rechaza el arranque de migraciones y conserva intacta la versión almacenada.
- [x] Se amplió la fixture de migración desde versión 4 para verificar que las sanciones históricas sobreviven al renombrado de `punishments` a `legacy_punishments`.
- [x] El workflow `.github/workflows/extended-staging.yml` ejecuta `mvn clean verify`, descarga Paper estable y valida su SHA-256 antes de levantar el servidor aislado.
- [x] Build Java 21 en el head `be807978`: 68 pruebas, 0 fallos, 0 errores y 0 omitidas ([Build #730](https://github.com/Mine-Source/Source-Admin/actions/runs/49101534439)).
- [x] LibertyBans 1.1.4: el job real de Paper volvió a pasar después de precargar Caffeine y Jakarta Inject desde un mirror Maven con los SHA-512 fijados por el proveedor ([integración #400](https://github.com/Mine-Source/Source-Admin/actions/runs/49101099514)).
- [x] La navegación GUI automatizada llegó al editor de reglas del mundo y detectó una regla global no disponible para el mundo seleccionado. Se corrigió el menú para enumerar las reglas disponibles en ese mundo, en lugar de leer ciegamente el registro global.
- [ ] Confirmar la navegación GUI completa después de la corrección (Diagnostics, reportes, HelpOP, sugerencias, selector de mundos, reglas, servidor y módulos) en la integración actual ([run #408](https://github.com/Mine-Source/Source-Admin/actions/runs/49101534422)).
- [ ] Completar el soak de una hora con cuatro clientes, al menos 100 ciclos de escritura por flujo y muestreo periódico de CPU/RSS.
- [ ] En el staging Paper, crear una copia real de la base de datos detenida con `VACUUM INTO`, validar su integridad, restaurarla sobre la base activa y comprobar que Paper vuelve a arrancar con los registros intactos ([run #22](https://github.com/Mine-Source/Source-Admin/actions/runs/49101534406)).
- [ ] Revisar los artefactos/logs del staging y corregir cualquier fallo antes de declarar la aceptación automatizada.

La ejecución extendida y la integración completa están vinculadas al PR #9. Los resultados solo se marcarán como aprobados después de que GitHub Actions termine con conclusión `success`. La validación con la configuración exacta del servidor de producción y la aceptación visual humana siguen siendo externas; no se consideran completadas por CI.
