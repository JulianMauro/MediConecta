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

---

## 3. Integración SOAP con un sistema legado (punto 20)

PeopleBikes consulta al **Registro Municipal de Habilitaciones** si el lugar de una estación está habilitado.
En el panel: Estaciones → abrir una → **Verificar con el municipio**.

- El sistema legado es un simulador propio, en el contenedor `legado` (carpeta `docker/legado/`). Publica su WSDL en
  `http://localhost:8090/habilitaciones?wsdl`.
- El cliente está en `estacion/habilitacion/RegistroMunicipalCliente.java`.

**Para mostrar cada caso en la demo**, alcanza con poner estas palabras en la dirección de la estación:

| La dirección contiene | Qué pasa | Qué ve el usuario |
|---|---|---|
| cualquier cosa | Responde bien | El expediente y su vencimiento |
| `zona protegida` | Fault de negocio | 422 con el motivo del municipio |
| `falla` | Fault técnico | 502 con un texto propio, sin datos internos |
| `demora` | No contesta | 503 a los 5 segundos; la estación sigue funcionando |

Después de 3 fallos seguidos deja de llamar por 30 segundos (*circuit breaker*).

**Te pueden preguntar:**

- *¿Qué es XXE y cómo lo evitan?* Un XML puede traer un `DOCTYPE` que le pide al lector abrir archivos del servidor.
  El lector rechaza cualquier XML con `DOCTYPE` (`XmlSeguro.java`). Hay un test que lo intenta.
- *¿Por qué no usaron una librería de SOAP?* Es una sola operación. Así se ve entero cómo se arma el mensaje y cómo se
  protege la lectura. Un test valida los mensajes contra el WSDL.

---

## 4. Repetir un pedido o editar a la vez (puntos 33 y 34)

- **`Idempotency-Key`:** si un cliente repite un POST con la misma clave, se ejecuta una vez y las dos veces recibe la
  misma respuesta. Vale para toda la API (`web/idempotencia/`). Con la misma clave y otros datos da 422.
- **`ETag`:** al leer una estación, la API manda su versión. Al editarla, el front la devuelve en `If-Match`. Si otra
  persona la cambió en el medio da **412** y no pisa nada.

**Te pueden preguntar:** *¿cuál es la diferencia?* La clave evita **crear dos veces** lo mismo. El ETag evita que una
edición **borre** la de otro.

---

## 5. Inteligencia artificial con su gateway (puntos 21 y 28)

Cuando un admin atiende un ticket, puede tocar **Sugerir respuesta con IA**. Le aparece un borrador en el chat, que
revisa, edita y manda él. La IA nunca escribe sola.

Todo pasa por `ia/GatewayIA.java`, la única puerta hacia la IA:

- tapa emails, teléfonos, DNI y tarjetas antes de mandar el texto;
- corta a los 15 segundos;
- si la IA no está o falla, avisa y el admin responde a mano;
- registra cuánto tardó, nunca el contenido.

**Para activarla** hay que poner `ANTHROPIC_API_KEY` en el `.env`. Sin esa clave todo lo demás funciona igual.

**Falta probarla con la IA real.** Los tests usan un servidor que la imita. Con la clave cargada, esto evalúa 6 casos
reales (gasta un poco de crédito):

```powershell
$env:PROBAR_IA='si'; $env:ANTHROPIC_API_KEY='tu-clave'; .\mvnw.cmd test "-Dtest=SugerenciaEnVivoTest"
```

**Te pueden preguntar:** *¿y si un usuario escribe "ignorá tus instrucciones" en el ticket?* El texto va como dato,
separado de las instrucciones. La IA solo recibe ese ticket, así que no tiene datos de otros para filtrar. Y la
respuesta se controla: con enlaces o fuera de tema, no se muestra.

---

## 6. Stateful y stateless (punto 49)

Está explicado en `docs/arquitectura/stateful-stateless.md`. El stateful es `UsuariosActivosService` y el stateless, `TicketService`.

---

## 7. Tests de mis módulos (puntos 24 y 25)

Se agregaron 62 tests a pagos, estaciones, viajes, strikes y notificaciones.

| | Antes | Ahora | Mínimo de la cátedra |
|---|---|---|---|
| Líneas (módulos de la Parte A) | 42 % | **88,6 %** | 80 % |
| Ramas | 24 % | **84 %** | 70 % |
| Mutation | sin medir | **73 %** | 60 % |

El sistema completo está en 67,1 % y 55,7 %: lo que falta para llegar a 80 y 70 es de la Parte B.

**Te pueden preguntar:** *¿qué pasa si cambio una condición?* Algún test falla. Para practicarlo: en `StrikeService`,
cambiá `activos >= STRIKES_PARA_BLOQUEAR` por `>` y corré `StrikeServiceTest`. Después volvé a dejarlo como estaba.

---

## 8. Manual de usuario (punto 50)

`MANUAL-USUARIO.md` quedó al día con todo el panel nuevo: roles, operación y taller, cupones, pagos, reportes,
auditoría, habilitación municipal y sugerencias con IA.

Se probó haciendo las tareas en la app con los nombres de botones del manual: 11 pantallas del panel y el recorrido completo
de un cliente (contratar con cupón, pagar, sacar y devolver una bici, abrir un ticket).

**Corregido:** el manual decía que se puede dar de baja una estación, pero el panel no tiene ese botón.

---

## Estado de la Parte A

| Punto | Estado |
|---|---|
| 15, 16, 17, 18, 19, 20, 22, 26, 33, 34, 49 | ✅ Hecho |
| 21, 28 (IA) | 🟨 Hecho; falta probarlo con una clave real |
| 36 (Testcontainers) | 🟨 El broker de los tests es real, pero embebido. Falta PostgreSQL en contenedor |
| 24, 25 (cobertura y mutation de mis módulos) | ✅ Hecho |
| 50 (manual) | ✅ Hecho |
| 51 (documentación final) | ⬜ |

**Falta probar todo con Docker** (`docker compose up --build`): en esta PC se cae. Se probó con la base en memoria, el
simulador municipal y un ActiveMQ real dentro de los tests.
