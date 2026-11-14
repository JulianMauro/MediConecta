# Pasarela de pagos: Mercado Pago (Checkout Pro)

## Cómo funciona

1. El usuario contrata un plan (o tiene un cargo por tiempo extra) → se crea un `Pago` **PENDIENTE**.
2. Toca **Pagar** → el backend crea una *preferencia* en MP (`POST /api/pagos/{id}/checkout`) y el front redirige al checkout de Mercado Pago. La tarjeta nunca pasa por nuestro servidor.
3. MP avisa por **webhook** (`POST /api/pagos/webhook/mercadopago`) y además devuelve al usuario a `/pagos/resultado?pago={id}`, que llama a `POST /api/pagos/{id}/sincronizar`.
4. En los dos casos el backend **le pregunta a la API de MP** cómo salió el pago. Solo si está `approved`, por el monto exacto, en ARS y con nuestra `external_reference`, confirma el `Pago`, y eso activa el plan o salda el strike.

Lo que dicen el navegador (`?status=approved`) o el cuerpo del webhook nunca alcanza para confirmar un pago.

| Situación | Qué pasa |
|---|---|
| Webhook repetido, o webhook + retorno a la vez | Bloqueo de fila + transición idempotente: una sola suscripción |
| Pago rechazado en MP | El `Pago` sigue PENDIENTE y el usuario puede reintentar con otro medio |
| Pago en proceso (efectivo, revisión) | Queda PENDIENTE y se confirma solo cuando llega el webhook |
| Monto distinto, o `Pago` anulado/rechazado | No se confirma; queda en el log como `ERROR` para revisarlo a mano |
| `POST /api/pagos/{id}/confirmar` con MP activo | 403: solo MP confirma pagos (soporte tiene su propio camino) |

Sin `MP_ACCESS_TOKEN` la app queda en **modo simulado**: "Pagar" confirma directo, como antes.

## Configurar (cuenta de prueba)

1. Entrá a <https://www.mercadopago.com.ar/developers/panel/app> y creá una aplicación (producto: *Checkout Pro*).
2. En **Cuentas de prueba** creá dos usuarios: un **vendedor** y un **comprador**.
3. Iniciá sesión con el **vendedor de prueba**, abrí la aplicación → **Credenciales de producción** y copiá el *Access Token*. (Las credenciales "productivas" de un usuario de prueba no mueven plata real.)
4. Completá el `.env`:

   ```
   MP_ACCESS_TOKEN=APP_USR-...   # del vendedor de prueba
   ```

5. Reiniciá el backend. `GET /api/pagos/pasarela` tiene que devolver `MERCADO_PAGO`.
6. Para pagar, entrá al checkout con el **comprador de prueba** (no con tu cuenta real) y usá una tarjeta de prueba:

   | Tarjeta | Número | CVV | Vencimiento |
   |---|---|---|---|
   | Mastercard | 5031 7557 3453 0604 | 123 | 11/30 |
   | Visa | 4509 9535 6623 3704 | 123 | 11/30 |

   El **nombre del titular** define el resultado: `APRO` aprobado, `OTHE` rechazado, `CONT` pendiente, `FUND` fondos insuficientes. DNI: 12345678.

## Webhook (opcional en local, obligatorio en producción)

MP no llega a `localhost`. Sin webhook igual funciona: el pago se confirma cuando el usuario vuelve del checkout. Para recibir webhooks:

1. Exponé el puerto con un túnel, por ejemplo `cloudflared tunnel --url http://localhost:8080` o `ngrok http 8080`.
2. Configurá en el `.env`:

   ```
   MP_NOTIFICATION_URL=https://<tu-tunel>/api/pagos/webhook/mercadopago
   ```

3. En el panel de la aplicación → **Webhooks**, cargá esa misma URL, tildá el evento **Pagos** y copiá la **clave secreta**:

   ```
   MP_WEBHOOK_SECRET=...
   ```

   Con la clave cargada, toda notificación sin firma `x-signature` válida se rechaza con 401. Con el perfil `prod`, la app no arranca si hay token y falta la clave.

## Variables

| Variable | Para qué |
|---|---|
| `MP_ACCESS_TOKEN` | Credencial del vendedor. Vacía = modo simulado. Solo vive en el backend. |
| `MP_WEBHOOK_SECRET` | Valida la firma de los webhooks. |
| `MP_NOTIFICATION_URL` | URL pública del webhook. Vacía = no se envía a MP. |
| `MP_FRONTEND_URL` | Retorno si el request no trae header `Origin` (normalmente lo trae). |
| `MP_API_URL` | Solo para apuntar a un stub en pruebas. |

## Pasar a producción

- Activá las credenciales de producción de **tu** cuenta y reemplazá `MP_ACCESS_TOKEN`.
- `MP_NOTIFICATION_URL` con el dominio real (https) y `MP_WEBHOOK_SECRET` del modo productivo.
- Los pagos aprobados que no se pudieron acreditar (log `ERROR ... devolver la plata`) se reintegran desde el panel de MP: este POC no implementa devoluciones.
