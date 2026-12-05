# Registro de la Parte A (Integración)

Qué se hizo, por qué y qué te pueden preguntar en la defensa. Lo más nuevo va abajo.
El detalle de cada cambio está en los commits del branch `final-integracion`.

---

## 1. El broker ya no pierde mensajes (puntos 16, 17, 18, 19 y 26)

**Antes:** con ActiveMQ apagado, crear un ticket tardaba 30 segundos, daba error 500 y el ticket se perdía.
Era el defecto crítico D-01.

**Ahora:**

| Qué | Cómo funciona | Dónde está |
|---|---|---|
| **Bandeja de salida** (patrón *Outbox*) | El mensaje se guarda en la base junto con el ticket, en la misma transacción. Un proceso aparte lo manda al broker y, si está caído, reintenta. | `mensajeria/salida/` |
| **Consumo único** (idempotencia) | Cada mensaje lleva un id. El consumidor lo anota y, si le llega repetido, lo descarta. | `mensajeria/consumo/` |
| **Cola de muertos** (DLQ) | Un mensaje que falla se reintenta 3 veces y después va a `ActiveMQ.DLQ`. Un admin puede verlo y reprocesarlo. | `mensajeria/muertos/` |
| **Tópico `viaje.eventos`** | Al terminar un viaje se publica un evento que reciben 2 suscriptores: estadísticas del usuario y notificación. | `viaje/messaging/`, `notificacion/messaging/` |

Endpoints nuevos: `GET /api/viajes/estadisticas`, `GET /api/admin/mensajes-muertos` y
`POST /api/admin/mensajes-muertos/reprocesar?id=…`.

**Tests:** `ResilienciaMensajeriaTest` levanta un ActiveMQ real, lo apaga, crea un ticket, lo prende y comprueba
que el aviso llega. También prueba el mensaje repetido, el inválido y el tópico.

**Te pueden preguntar:**

- *¿Por qué no mandar el mensaje directo?* Porque la base y el broker son dos sistemas: si uno confirma y el
  otro falla, quedan inconsistentes. Guardando el mensaje en la base, o se guardan los dos o ninguno.
- *¿Puede llegar dos veces?* Sí: si la app se corta justo después de enviarlo. Por eso el consumidor es idempotente.
- *¿Por qué cola para tickets y tópico para viajes?* El ticket lo tiene que atender uno solo. El fin de un viaje
  les interesa a varios, y el viaje no necesita saber a quiénes.
- *¿Y si un suscriptor está apagado?* La suscripción es **durable**: el broker le guarda los mensajes.

---

## 2. Todos los errores en un solo formato, y tokens ajenos rechazados (puntos 15 y 22)

**Antes:** la API devolvía tres formatos de error distintos.

**Ahora:** todos salen como **Problem Details** (RFC 9457): `title`, `status` y `detail`, con tipo
`application/problem+json`. También los que nacen antes de llegar a los controllers: sin token (401), sin permiso
(403) y fuerza bruta (429). Un error inesperado da 500 sin mostrar nada interno.

- Código: `web/GlobalExceptionHandler.java` y `web/Problema.java`. El front ahora lee `detail`.
- Se manda además `message`, igual a `detail`, para no romper lo que ya lo usaba. El estándar permite campos extra.
- El **JWT** ahora lleva emisor (`peoplebikes`) y se rechaza cualquier otro. Al actualizar, hay que volver a iniciar sesión.

**Tests:** `ProblemDetailsTest` prueba cada código, y un token vencido, de otro emisor y con otra firma.

**Te pueden preguntar:** *¿por qué validar el emisor si ya se valida la firma?* Porque si otro sistema comparte la
clave, sus tokens tendrían firma correcta. El emisor los distingue.
