# SourceAdmin — checklist de preproducción

Esta lista es la puerta de aceptación manual antes de producción. CI demuestra compilación y flujos automatizados; no sustituye las pruebas en una copia del servidor real.

## Alcance e independencia

- [ ] Instalar SourceAdmin solo, sin SourceCore, SourceChat ni otros plugins Source; confirmar que arranca y sus funciones administrativas funcionan.
- [ ] Confirmar que SourceAdmin no registra ni reemplaza `/ban`, `/tempban`, `/unban`, `/mute`, `/tempmute`, `/unmute`, `/kick` ni `/warn`.
- [ ] Instalar SourceChat por separado y confirmar que no es necesario para iniciar, configurar ni utilizar SourceAdmin.
- [ ] Confirmar que no se requieren BungeeCord, Velocity, proxy, servicios externos ni almacenamiento compartido.
- [ ] Verificar que la ausencia o fallo de LuckPerms, PlaceholderAPI, Discord webhook o un proveedor de sanciones no deshabilita módulos administrativos ajenos.

## API pública v1

- [ ] Verificar el servicio Bukkit después del bootstrap y la coincidencia de versión API.
- [ ] Verificar que el JAR independiente contiene solo las clases públicas de API y coincide con la versión del plugin.
- [ ] Registrar y retirar un addon desde su propietario; comprobar limpieza automática al desactivar el plugin propietario y al cerrar SourceAdmin.
- [ ] Confirmar que IDs duplicados/reservados fallan sin reemplazar addons existentes.
- [ ] Confirmar callbacks en el hilo principal y snapshots inmutables.
- [ ] Confirmar que un addon puede declarar SourceAdmin como dependencia blanda y continuar funcionando si el servicio no está disponible.

## Entorno y almacenamiento

- [ ] Probar en Paper **1.21.11** y Java **21**, con copia completa del servidor y de `plugins/SourceAdmin/`.
- [ ] Confirmar que una instalación nueva crea archivos YAML, SQLite y copias de seguridad sin errores.
- [ ] Confirmar que las migraciones llegan a schema version **6** y son idempotentes.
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
- [ ] AdvancedBan, LibertyBans y otros proveedores: confirmar que SourceAdmin no inventa compatibilidad ni desactiva módulos no relacionados. Sus adaptadores aún requieren implementación y validación independiente.
- [ ] Si hay varios proveedores activos, confirmar que no se selecciona uno arbitrariamente.
- [ ] No habilitar el adaptador en producción hasta aceptar la versión exacta del proveedor en staging.

## Integraciones, GUI e idiomas

- [ ] Discord está desactivado por defecto; validar HTTPS-only, host permitido, límites, mention-safe, asincronía y ausencia de secretos en logs.
- [ ] Confirmar que ninguna URL/webhook se registra en logs.
- [ ] Probar todas las opciones visibles de las GUI con permisos concedidos y retirados; no debe haber botones inertes.
- [ ] Probar español e inglés, sonidos, confirmaciones, autocompletado y mensajes de error.
- [ ] Probar PlaceholderAPI con y sin el plugin instalado.
- [ ] Confirmar que SourceAdmin funciona igual con SourceChat presente o ausente.

## Criterio de salida

- [ ] Build Java 21 / Maven verify y suite consolidada completadas.
- [ ] Smoke standalone Paper 1.21.11 completado sin SourceChat ni proveedor de sanciones.
- [ ] Smoke separado de selección fail-closed con proveedor de sanciones sin API completado.
- [ ] Hash SHA-256 del JAR del plugin verificado.
- [ ] Backup, permisos reales, migración y recuperación aceptados en staging.
- [ ] Prueba prolongada y carga representativa completadas antes de declarar producción.

Folia, dashboard web, bot de Discord y adaptadores universales de sanciones no forman parte de esta versión.
