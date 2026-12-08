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
- SourceAdmin ofrece una capa de integración para presentar flujos administrativos y consultar/aplicar acciones únicamente mediante APIs públicas o comandos oficiales documentados del proveedor.
- Nunca se escriben tablas privadas de terceros ni se deduce compatibilidad por el nombre del plugin.
- Cada adaptador declara capacidades reales, versión/API compatible y limitaciones. Si no puede garantizar una operación, la oculta o la marca como no disponible.
- Un proveedor desconocido puede integrarse mediante un addon/adaptador externo o un contrato configurable explícito; no se promete compatibilidad universal automática sin una interfaz utilizable.
- Si no hay proveedor de sanciones, el resto de SourceAdmin sigue funcionando normalmente. No se debe activar un sistema nativo de sanciones como sustituto silencioso.
- No se debe bloquear el arranque ni desactivar reportes, staff, auditoría u otras funciones porque haya varios proveedores instalados. Se deshabilita solo la integración ambigua y se informa con claridad.

## SourceChat: integración opcional

SourceAdmin no importa clases de SourceChat, no exige su instalación y no comparte su base de datos. La comunicación opcional debe usar un contrato público o permisos/eventos documentados, con detección y degradación segura. El canal privado del staff, los reportes y HelpOP pertenecen a SourceAdmin; el chat público y sus sistemas sociales pertenecen a SourceChat.

## API pública y addons

La API pública de SourceAdmin es una superficie de extensibilidad para que plugins externos puedan registrar addons sin acceder a clases internas. Debe evolucionar con versionado semántico, contratos estables, lifecycle seguro, capacidades explícitas y documentación de compatibilidad.

La API de addons no debe convertir a SourceAdmin en dependencia de otros plugins. Un addon debe declarar SourceAdmin como dependencia blanda y desactivarse limpiamente cuando el servicio no esté disponible. Las integraciones entre plugins Source deben seguir siendo opcionales.

Los contratos para proveedores de sanciones, si se exponen a terceros, deben diseñarse como SPI público versionado independiente del modelo interno actual; no se debe publicar directamente `PunishmentBackend` ni tipos internos.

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

## Brechas que deben cerrarse en el código actual

La implementación 1.1.0-rc.1 todavía conserva un módulo y comandos de sanciones nativos SQLite, un backend interno de proveedor, un adaptador LiteBans específico y un marcador de mute que puede consumir SourceChat. También detecta AdvancedBan/LibertyBans sin adaptarlos. Esas piezas no representan todavía el objetivo final descrito aquí.

La siguiente refactorización debe:
1. Retirar el backend nativo SQLite de sanciones como autoridad de fallback.
2. Convertir sanciones en una integración opcional y desacoplada; mantener LiteBans solo mediante API pública y añadir adaptadores cuando exista contrato público verificable.
3. Sustituir la detección que desactiva sanciones por proveedor por selección/estado de adaptadores que no afecte a módulos no relacionados.
4. Aislar el puente de mute hacia SourceChat como integración opcional; no conceder ni requerir permisos especiales de SourceChat para el funcionamiento de SourceAdmin.
5. Revisar comandos, menús, permisos, configuración, migraciones, mensajes y documentación para eliminar las funciones que SourceAdmin no debe poseer.
6. Mantener la API pública v1 de addons compatible; diseñar por separado cualquier SPI futuro para proveedores.
7. Ejecutar una única validación consolidada de compilación y flujos críticos al terminar la refactorización.

No declarar esta refactorización terminada hasta que el código, no solo la documentación, cumpla estos requisitos.
