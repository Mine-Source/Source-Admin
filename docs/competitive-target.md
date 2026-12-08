# Objetivo competitivo de SourceAdmin

El objetivo no es superar plugins administrativos pequeños: SourceAdmin debe competir con suites integrales como **UniversalAdmin** y, en el dominio de sanciones, con especialistas como **LibertyBans** y **LiteBans**.

No se declara superioridad por cantidad de comandos. Una capacidad solo se considera completa cuando incluye autorización granular, validación, persistencia correcta, auditoría, ejecución asíncrona donde corresponde, recuperación ante fallos, documentación y evidencia reproducible.

## Referencias de mercado

| Referencia | Fortaleza que debemos igualar |
|---|---|
| UniversalAdmin | Administración integral, GUI y comandos coherentes, perfiles, moderación, staff mode, reportes, mantenimiento, mundos, rendimiento, auditoría y redes Velocity/Bungee |
| LibertyBans | API pública estable, consultas eficientes, UUID/IP, sanciones temporales, historial, exenciones jerárquicas, layouts/escalation, scopes y sincronización multi-instancia |
| LiteBans | Sanciones maduras, persistencia y sincronización de red, API y herramientas de administración e historial |

## Estado real de SourceAdmin en esta rama

### Capacidades presentes

- Administración de jugadores, inventarios online, snapshots recuperables, notas y herramientas.
- Staff mode con recuperación persistente, vanish, freeze y staff chat.
- Sanciones nativas con historial; adaptador de API pública LiteBans 0.6.1.
- Reports, HelpOP y sugerencias persistentes con límites, cooldowns y protección frente a duplicados concurrentes.
- Mantenimiento persistente, whitelist, operadores, anuncios, centro de comandos y controles de servidor.
- Auditoría persistente, exportación, GUI configurable, permisos granulares, EN/ES.
- Integraciones opcionales LuckPerms, PlaceholderAPI y webhooks HTTPS de Discord.

### Brechas frente a los grandes

| Dominio | Estado | Objetivo |
|---|---|---|
| Red Velocity/Bungee | No implementado | Coordinación real de jugadores, staff, reportes, sanciones y auditoría entre servidores |
| Persistencia de red | SQLite local | Backend remoto transaccional con migraciones, pool, timeouts y recuperación; SQLite seguirá como modo simple |
| Sanciones IP y alts | No implementado | UUID/IP, consulta de alts con controles de privacidad, exenciones y scopes |
| LibertyBans / AdvancedBan | Solo detección y bloqueo preventivo | Adaptadores oficiales, versionados y sin acceso a tablas privadas |
| API de extensiones | API pública v1 de lifecycle, estado de módulos y capacidades del proveedor de sanciones | Ampliar con contratos estables de dominio sin exponer internals; compatibilidad semántica y pruebas de terceros |
| Motor de acciones | Permisos y auditoría repartidos por servicios | Pipeline común: autorización, validación, confirmación, ejecución, resultado y auditoría |
| Rendimiento observable | Herramientas administrativas básicas; profiling fuera de alcance | Métricas y diagnóstico con coste acotado, sin bloquear el hilo principal |
| Pruebas operativas | CI y smoke tests; falta soak real | Integración de proveedores, red, carga y recuperación en staging |

## Orden de ejecución

### P0 — Integridad y contrato de dominio

1. Consolidar el modelo de sanciones y el contrato de backend; declarar capacidades por proveedor para no fingir soporte.
2. Terminar la integración LiteBans en un servidor real y añadir LibertyBans mediante su API oficial, no por SQL ni comandos frágiles.
3. Unificar autorización, validación, confirmación y auditoría de acciones críticas sin refactor masivo de todos los módulos.
4. Mantener código, README, checklist y configuración sincronizados antes de etiquetar una RC.

### P1 — Capacidades de red

1. Diseñar protocolo y almacenamiento compartido antes de añadir comandos cross-server.
2. Separar transporte, persistencia y dominio para soportar Velocity/Bungee sin acoplar el core a un proxy.
3. Añadir sincronización idempotente, identificadores de evento, deduplicación, tolerancia a desconexión y política explícita ante particiones.
4. No anunciar soporte de red hasta demostrar sanciones y auditoría coherentes en dos servidores y un proxy.

### P2 — Madurez de plataforma

1. Ampliar API pública v1 con servicios de dominio, compatibilidad semántica y ejemplos de terceros.
2. Migraciones versionadas y probadas para SQLite y backend remoto.
3. Herramientas de observabilidad con coste acotado.
4. Importadores y compatibilidad de migración desde proveedores existentes.
5. Documentación de operador, administrador y desarrollador separada y completa.

## Criterio de victoria

SourceAdmin solo podrá considerarse competitivo con las suites grandes cuando sus capacidades de red, almacenamiento, API, moderación y auditoría hayan sido implementadas y verificadas. Los benchmarks deben medir operaciones reales, latencia, consistencia, memoria, carga de consultas y recuperación; no basta con contar clases, comandos o tests.

**Estado actual:** base integral local competitiva, pero todavía no equivalente a UniversalAdmin en redes ni a LibertyBans/LiteBans en profundidad de sanciones multi-instancia. Esta rama es preproducción y no representa una declaración de superioridad.
