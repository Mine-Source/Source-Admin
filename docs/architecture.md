# SourceAdmin — arquitectura y límites de responsabilidad

Estado: decisión arquitectónica para SourceAdmin 1.x. Este documento prevalece sobre descripciones antiguas que contradigan estos límites.

## Propósito

SourceAdmin es una suite de administración general para un servidor Paper individual. Su responsabilidad es proporcionar herramientas administrativas, flujos de trabajo del staff, soporte a la comunidad, auditoría, mantenimiento e integraciones. No es un paquete Essentials, un plugin de chat ni un proveedor de sanciones especializado.

## Independencia obligatoria

- SourceAdmin funciona sin SourceCore, SourceChat ni cualquier otro plugin Source.
- SourceChat funciona sin SourceAdmin. Lo mismo aplica a todos los demás plugins Source.
- Ningún plugin Source es una dependencia obligatoria de otro.
- Las integraciones son opcionales, detectadas de forma segura y aisladas detrás de adaptadores.
- La ausencia, desactivación, fallo o actualización incompatible de una integración nunca debe impedir el arranque ni romper las funciones nativas no relacionadas.
- No se requieren BungeeCord, Velocity, proxy, control plane, servicios externos ni almacenamiento compartido.

## Propiedad de funcionalidades del ecosistema

| Proyecto | Responsabilidad exclusiva |
| --- | --- |
| SourceCore | Essentials general, protección operativa y rendimiento |
| SourceAdmin | Herramientas administrativas, staff, reportes, HelpOP, auditoría, mantenimiento y automatización administrativa |
| SourceChat | Chat, canales, formato, comunicación y cosméticos sociales |
| SourceEconomy | Economía, cuentas y transacciones |
| SourceWarp | Homes, warps, RTP y spawn |
| SourceGames | Eventos y minijuegos |
| SourceCosmetic | Cosméticos y efectos visuales |
| SourceFishing | Sistema especializado de pesca |

Una herramienta de administración puede actuar sobre una función de otro plugin mediante su API opcional, pero no debe duplicar ni apropiarse de su almacenamiento o lógica.

## Sanciones: integración, no competencia

SourceAdmin no debe convertirse en otro LiteBans, AdvancedBan o LibertyBans ni mantener una autoridad paralela de bans/mutes/warns.

- Los proveedores especializados conservan íntegramente la autoridad, persistencia, expiración, enforcement e historial de sus sanciones.
- SourceAdmin integra únicamente proveedores que tengan un adaptador interno incluido y validado; el proveedor conserva su autoridad y sus datos.
- Nunca se escriben tablas privadas de terceros ni se deduce compatibilidad por el nombre del plugin.
- Cada adaptador declara capacidades reales, versión/API compatible y limitaciones. Si no puede garantizar una operación, la oculta o la marca como no disponible.
- Los adaptadores de sanciones habilitados se limitan a LiteBans, AdvancedBan y LibertyBans, sujetos a las comprobaciones de API y aceptación exacta de versión descritas en la rama de preproducción.
- Si no hay proveedor de sanciones, el resto de SourceAdmin sigue funcionando normalmente. No se debe activar un sistema nativo de sanciones como sustituto silencioso.
- No se debe bloquear el arranque ni desactivar reportes, staff, auditoría u otras funciones porque haya varios proveedores instalados. Se deshabilita solo la integración ambigua y se informa con claridad.

## SourceChat: integración opcional

SourceAdmin no importa clases de SourceChat, no exige su instalación y no comparte su base de datos. No existe un puente de comunicación ni de sanciones entre ambos plugins en 1.1.x. El canal privado del staff, los reportes y HelpOP pertenecen a SourceAdmin; el chat público y sus sistemas sociales pertenecen a SourceChat.

## Principios de ingeniería

1. Módulos pequeños, independientes y desactivables.
2. Fail-safe/fail-closed solo en la operación afectada, nunca apagando módulos ajenos.
3. Poka-Yoke: validar configuración, permisos, IDs, capacidades y entradas antes de ejecutar acciones.
4. Operaciones de I/O fuera del hilo principal; Bukkit API en el hilo permitido.
5. Almacenamiento propio limitado a datos que SourceAdmin realmente posee: preferencias, reportes, HelpOP, sugerencias, notas administrativas, snapshots y auditoría.
6. No duplicar datos que pertenecen a proveedores externos.
7. Compatibilidad declarada y probada; no prometer soporte por detección superficial.
8. Pruebas consolidadas de contratos y flujos críticos; evitar tests triviales redundantes.
9. Mantener el objetivo de un solo servidor Paper y Java 21 en esta línea.

## Estado de implementación en esta rama

La refactorización ya aplicada en esta rama:
- Retira el backend SQLite nativo de sanciones como fallback activo.
- Archiva los registros históricos que existían en la tabla nativa mediante migración, sin borrarlos.
- Elimina los alias globales de sanciones del descriptor; los comandos siguen perteneciendo al proveedor especializado.
- La integración de sanciones permanece desactivada por defecto y solo registra un adaptador cuando su API pública está presente, hay un único proveedor conocido activo y su versión exacta fue aceptada.
- Si falta un proveedor compatible o hay ambigüedad, no se ofrece gestión de sanciones; los módulos de staff, reportes, HelpOP, auditoría y servidor siguen habilitados.
- Retira el enforcement duplicado de login/chat y el marcador de mute específico para SourceChat. SourceAdmin no necesita ni consulta SourceChat para funcionar.

## Aceptación pendiente antes de producción

1. Completar aceptación manual en un servidor staging real: permisos efectivos, menús, configuración, módulos, recuperación de inventario y flujos administrativos completos.
2. Validar LiteBans con la versión exacta instalada en staging antes de habilitar el módulo de sanciones.
3. Ejecutar prueba prolongada y benchmark representativo en Paper 1.21.11 real.

AdvancedBan y LibertyBans tienen adaptadores en la rama de preproducción, pendientes de staging con sus JAR oficiales. Los proveedores genéricos, Folia y dashboard web no forman parte del alcance 1.1.x.

No declarar paridad o superioridad global sin comparar únicamente funcionalidades que pertenecen al alcance de SourceAdmin y probarlas bajo condiciones equivalentes.

## Integraciones de administración

- LuckPerms es el proveedor de permisos preferente y conserva la autoridad de usuarios, grupos, nodos, herencias y tracks. SourceAdmin opera mediante su API oficial.
- El contrato interno PermissionBridge desacopla la GUI del proveedor. Un segundo plugin de permisos requiere un adaptador propio que implemente las operaciones soportadas y declare sus capacidades; Bukkit no ofrece una API universal para administrar grupos y herencias.
- CoreProtect conserva sus registros como fuente de verdad. SourceAdmin consulta su API pública de forma asíncrona y nunca accede directamente a sus tablas.
- La integración de CoreProtect requiere API v13 (CoreProtect 25.0+) y expone historial de bloques, entidades, contenedores y transacciones de objetos. Las consultas se limitan a 30 días y 100 resultados por categoría.
- El perfil no expone historial de chat ni comandos de CoreProtect en esta etapa. Los rollbacks/restores tampoco se habilitan sin un flujo separado de previsualización, alcance y confirmación.

## Perfil de investigación y expedientes

El perfil del jugador centraliza notas internas, historial de sanciones del proveedor activo, reportes presentados contra el jugador y, si CoreProtect está disponible, su actividad registrada. Los expedientes de reporte conservan asignación, estado, comentarios internos y ubicación inicial; desde el expediente se puede abrir la investigación de CoreProtect sin duplicar registros externos.

## Seguridad administrativa Poka-Yoke

- Las confirmaciones críticas son de dos etapas: armar la acción y volver a confirmar.
- La autorización se vuelve a comprobar al armar y al ejecutar; cada confirmación se consume una sola vez.
- Reinicio, apagado, sanciones, revocaciones, muerte, vaciado/restauración de inventario, eliminación de entidades y mantenimiento usan el flujo reforzado.
- El vaciado de inventario solo continúa después de guardar correctamente un snapshot de recuperación.
- Los cambios de permisos de LuckPerms preservan nodos contextuales y temporales cuando la GUI modifica nodos globales; la eliminación de nodos globales no borra asignaciones contextuales.
- Los ciclos de herencia de grupos se rechazan antes de guardar.

CoreProtect se enlaza de forma reflectiva contra la interfaz pública `CoreProtectAPI` del plugin instalado. Esto evita una dependencia binaria o de compilación que todavía no está publicada para API v13; la integración valida `APIVersion() >= 13` antes de activarse. Cuando CoreProtect no está instalado, SourceAdmin no resuelve ni carga sus clases.


## Coexistencia opcional con SourceGames

SourceAdmin no depende de SourceGames. Si SourceGames está instalado, sus jugadores inscritos/participantes publican el metadato Bukkit `sourcegames:active-session` mientras el snapshot del minijuego es la autoridad sobre inventario y estado. SourceAdmin respeta ese marcador y bloquea acciones que el cierre de la partida sobrescribiría (curación, modo, vuelo, atributos, XP, efectos, limpieza, edición de inventario y restauración de snapshots). La ficha, notas, reportes e historial siguen disponibles. Si SourceGames no está instalado, SourceAdmin funciona igual.
