# PeopleBikes — Diferencias entre alcance y código

Resultado de revisar [DOCUMENTACION.md](DOCUMENTACION.md) (alcance funcional, componentes y
patrones) contra el código al 26/10/2026, rama `pasarela-de-pagos`. Son los puntos a decidir:
implementarlos o ajustar el alcance.

| Tema | Situación en el código |
|---|---|
| F-37 Eliminar almacén | No hay endpoint. Coincide con la regla "nada se borra": se sugiere sacarla del alcance o cambiarla por "desactivar". |
| F-40 Historial de movimientos | Los traslados se guardan, pero no hay `GET /api/movimientos-bicis`. |
| F-48 Viajes de cualquier usuario | Solo desde soporte, los últimos viajes del dueño de un ticket. |
| F-07 Baja de usuario | Existe en la API; el panel de Usuarios no tiene el botón (solo "Ocultar", que es una preferencia local del navegador). |
| Desbloqueo de cuenta | El backend no desbloquea al pagar, pero el aviso de "Mi cuenta" dice *"Saldá los pagos de tiempo extra para desbloquearla"*. El texto del frontend debería indicar que hay que abrir un ticket. |
| Vencimiento de suscripciones | Nada pasa una suscripción a `VENCIDA`: la vigencia se calcula por `fechaFin`. En el historial una suscripción vencida puede seguir figurando "Activo". |
| Cola `viaje.eventos` | Está configurada en `application.properties`, pero ningún componente la usa. |
| Migration Manager | Existe el rol `SUPERADMIN` y su seeder; la funcionalidad está planificada en `PLAN-migration-manager.md`, sin implementar. |

Los documentos originales describían 13 componentes de dominio; hoy son 16 (se sumaron
`tickets`, `chatP2P` y `soporte`), más la integración con Mercado Pago dentro de `pago` y los
paquetes de infraestructura `mensajeria` y `persistencia`.
