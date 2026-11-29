# PeopleBikes — Mapa de módulos, funciones e interacciones

Complementa a [DIAGRAMAS.md](DIAGRAMAS.md) y a [DOCUMENTACION.md](DOCUMENTACION.md):
allá está el modelo de dominio, los flujos de negocio y el detalle de cada componente;
acá está **qué función expone cada módulo y qué función de otro módulo invoca**.

Todo lo que sigue está extraído del código, no del diseño previsto: las flechas son
imports y llamadas reales en `src/main/java/com/mediconecta/modulos/` (revisado el
26/10/2026, rama `pasarela-de-pagos`).

Cada módulo repite las mismas cinco capas:

```
controller  →  recibe HTTP, valida el rol (@PreAuthorize), no tiene lógica
service     →  la lógica de negocio y las transacciones  ←── las flechas salen de acá
repository  →  Spring Data JPA
entity      →  la tabla y sus invariantes
dto         →  lo que entra y sale por HTTP (nunca se expone la entity)
```

`tickets` y `chatP2P` suman un paquete `messaging` (productores y consumidores JMS) y
`pago` suma `mercadopago` (la integración con la pasarela).

---

## 1. Mapa general: módulos, sus funciones y quién llama a quién

Tres tipos de flecha, y la diferencia importa:

- **Línea llena** = un servicio llama a otro servicio. Acoplamiento fuerte y explícito.
- **Línea punteada** = un servicio lee el *repositorio* de otro módulo, sin pasar por
  su servicio. Acoplamiento por datos: más rápido de escribir, pero saltea las reglas
  que ese módulo pudiera tener.
- **Flecha hacia ActiveMQ** = el módulo publica o consume mensajes en la cola.

```mermaid
flowchart LR
    subgraph ACC["Acceso y cuenta"]
        AUTH["auth<br/>login()<br/>refresh()"]
        USU["usuario<br/>crear() · listar()<br/>registrarCliente()<br/>obtenerPorId()<br/>actualizar() · desactivar()"]
        BLO["usuario · bloqueo<br/>estaBloqueado()<br/>obtenerActivo()<br/>desbloquear()"]
    end

    subgraph COM["Comercial"]
        MEM["membresia<br/>crear() · listar()<br/>obtenerPorId()<br/>desactivar()"]
        SUS["suscripcion<br/>contratar()<br/>listarPropias()<br/>cancelar()"]
        PAG["pago<br/>crear() · listarPropios()<br/>obtener() · buscarMembresiaPendiente()<br/>confirmar() · confirmarPorPasarela()<br/>rechazar()"]
        MPS["pago · mercadopago<br/>iniciarCheckout()<br/>procesarNotificacion()<br/>sincronizar()"]
    end

    subgraph INF["Infraestructura"]
        EST["estacion<br/>crear() · actualizar()<br/>geocodificar()<br/>listar() · obtenerPorId()<br/>desactivar()"]
        ANC["anclaje<br/>agregar()<br/>listarPorEstacion()<br/>marcarFueraServicio()<br/>habilitar()"]
        FLO["flota · bicicleta<br/>crear() · listar()<br/>obtenerPorId()<br/>cambiarEstadoEnAlmacen()"]
        ALM["almacen<br/>crear() · listar()<br/>obtenerPorId()"]
        LOG["logistica<br/>registrar()"]
        GEO["geocoding<br/>geocodificar()<br/>· Google Maps API ·"]
    end

    subgraph OPE["Operación"]
        VIA["viaje<br/>iniciar() · finalizar()<br/>obtenerActual() · listarPropios()<br/>enCursoParaCerrar()<br/>cerrarEnAnclaje() · cerrarEnAlmacen()"]
        STR["strike<br/>generarPorExceso()<br/>listarPropios()<br/>listarDeUsuario()"]
        NOT["notificacion<br/>crear()<br/>listarPropias()<br/>listarNoLeidas()<br/>marcarLeida()"]
        MON["monitoreo<br/>incrementar() · decrementar()<br/>obtenerActual()<br/>listarHistorial()<br/>guardarSnapshot()"]
    end

    subgraph SOP["Soporte"]
        TIC["tickets<br/>crear() · listarPropios()<br/>listarAbiertos() · listarAsignados()<br/>tomar() · resolver()"]
        CHAT["chatP2P<br/>enviar()<br/>recibirNuevos()<br/>historial()"]
        SOPO["soporte<br/>resumen() · cerrarViaje()<br/>corregirViaje() · anularStrike()<br/>confirmarPago() · desbloquear()<br/>anclajeFueraDeServicio()"]
    end

    MQ[["ActiveMQ<br/>tickets.nuevos · chat.p2p"]]
    MPAPI(["Mercado Pago API"])

    %% --- llamadas servicio a servicio ---
    ANC ==>|"valida que la estación exista"| EST
    EST ==>|"geocodificar()"| GEO
    SUS ==>|"pagoService.crear()<br/>buscarMembresiaPendiente()"| PAG
    VIA ==>|"generarPorExceso() si excedió"| STR
    VIA ==>|"incrementar() / decrementar()"| MON
    STR ==>|"pagoService.crear() tiempo extra"| PAG
    STR ==>|"notificacionService.crear()"| NOT
    MPS ==>|"confirmarPorPasarela()"| PAG
    MPS ==>|"preferencias y pagos"| MPAPI
    SOPO ==>|"enCursoParaCerrar()<br/>cerrarEnAnclaje() / cerrarEnAlmacen()"| VIA
    SOPO ==>|"confirmar()"| PAG
    SOPO ==>|"marcarFueraServicio()"| ANC
    SOPO ==>|"enviar() mensaje al usuario"| CHAT
    SOPO ==>|"crear() aviso SOPORTE"| NOT

    %% --- lecturas de repositorio ajeno ---
    AUTH -.->|"UsuarioRepository"| USU
    SUS -.->|"Membresia + Usuario"| MEM
    PAG -.->|"activa la suscripción al confirmar"| SUS
    PAG -.->|"marca el strike como saldado"| STR
    STR -.->|"crea el bloqueo a los 3 strikes"| BLO
    VIA -.->|"exige plan vigente"| SUS
    VIA -.->|"exige cuenta no bloqueada"| BLO
    VIA -.->|"mueve el estado de la bici"| FLO
    VIA -.->|"libera / ocupa el anclaje"| ANC
    MON -.->|"cuenta viajes en curso"| VIA
    FLO -.->|"ubicación en depósito"| ALM
    LOG -.->|"traslada en lote"| FLO
    LOG -.->|"origen / destino"| ALM
    LOG -.->|"anclajes destino"| ANC
    TIC -.->|"viaje reportado (propio)"| VIA
    CHAT -.->|"participantes y estado"| TIC
    SOPO -.->|"ticket en atención"| TIC
    SOPO -.->|"anula strike y cobro"| STR
    SOPO -.->|"levanta el bloqueo"| BLO
    SOPO -.->|"plan vigente del resumen"| SUS
    SOPO -.->|"almacén del cierre"| ALM

    %% --- mensajería ---
    TIC ==>|"TicketProducer → TicketListener"| MQ
    CHAT ==>|"ChatCola: enviar / recibirPendientes"| MQ
```

> **No hay ciclos.** Ningún módulo depende de otro que dependa de él, ni directa ni
> transitivamente. Por eso el sistema se puede leer de arriba hacia abajo:
> `soporte` y `mercadopago` orquestan desde afuera, `viaje` orquesta el recorrido,
> `strike` reacciona, `pago` y `notificacion` son terminales. Ningún servicio de dominio
> conoce a `soporte`: soporte los usa a ellos.

---

## 2. Los orquestadores

De los 16 módulos, la mayoría son CRUD (o casi): reciben un request, validan y
persisten. Los que concentran la lógica del negocio son cuatro (`viaje`, `strike`,
`pago` con su integración `mercadopago`, y `soporte`), y son los que hay que mirar primero:

| Módulo | Función que orquesta | Qué coordina |
|---|---|---|
| `viaje` | `cerrarEnAnclaje()` (vía `finalizar()`) | anclaje + bicicleta + monitoreo + strike |
| `strike` | `generarPorExceso()` | pago + notificación + bloqueo de cuenta |
| `pago` | `confirmar()` / `confirmarPorPasarela()` | activa suscripción **o** salda strike, según el concepto |
| `pago · mercadopago` | `procesarNotificacion()` / `sincronizar()` | API de Mercado Pago + confirmación del pago |
| `soporte` | cada acción (`cerrarViaje()`, `anularStrike()`…) | viaje, strike, pago, bloqueo, anclaje + chat + notificación + auditoría |

`PagoService` es el punto donde el dinero mueve el estado del sistema: los dos caminos
de confirmación (`confirmar()` manual —modo simulado o soporte— y
`confirmarPorPasarela()` —webhook o retorno de Mercado Pago—) terminan en el mismo
método privado, que activa una suscripción si el pago era de un plan o da por saldado
un strike si era de tiempo extra. Es idempotente: confirmar dos veces no aplica los
efectos dos veces.

---

## 3. Secuencia real: devolver la bici fuera de tiempo

El camino de excepción completo, con los nombres de método tal como están en el
código. Es la interacción más densa del flujo del cliente — toca seis módulos.

```mermaid
sequenceDiagram
    autonumber
    actor C as Cliente
    participant VC as ViajeController
    participant VS as ViajeService
    participant MS as UsuariosActivosService
    participant SS as StrikeService
    participant PS as PagoService
    participant NS as NotificacionService

    C->>VC: POST /api/viajes/finalizar
    VC->>VS: finalizar(usuarioId, request)

    VS->>VS: findEnCursoParaCerrar() (bloquea la fila del viaje)
    VS->>VS: cerrarEnAnclaje(viaje, anclajeId, ahora, false)
    VS->>VS: findParaOcupar() y valida que el anclaje esté LIBRE
    VS->>VS: viaje.cerrar() · bici.anclarEn() · anclaje.ocupar()
    VS->>MS: decrementar()

    alt el viaje excedió el tiempo del plan (y no se condonó)
        VS->>SS: generarPorExceso(usuario, viaje)
        SS->>SS: crea el Strike
        SS->>SS: monto = minutos excedidos × tarifaMinutoExtra
        SS->>PS: crear(usuario, viaje, null, TIEMPO_EXTRA, monto)
        PS-->>SS: Pago PENDIENTE
        SS->>SS: strike.asociarPago(pago)
        SS->>NS: crear(usuario, viaje, TIEMPO_EXTRA, mensaje)
        SS->>SS: evaluarBloqueo(usuario)
        alt acumula 3 strikes activos
            SS->>SS: guarda BloqueoCuenta
            SS->>NS: crear(usuario, null, BLOQUEO, mensaje)
        end
    end

    VS-->>VC: ViajeResponse
    VC-->>C: 200 OK
```

El strike nace **activo**. Se salda cuando el cliente paga: la confirmación del pago
busca el strike asociado y lo marca saldado. **Pagar no desbloquea la cuenta.** Si
llegó a tres activos, el bloqueo lo levanta un ADMIN: con
`BloqueoCuentaService.desbloquear()` (API), con `SoporteService.desbloquear()` desde un
ticket, o solo, cuando soporte anula strikes y el usuario baja del umbral
(`SoporteService.anularStrike()`).

---

## 4. Secuencia real: ticket de soporte

El flujo de soporte combina REST y mensajería: la cola avisa que hay un ticket nuevo y
transporta el chat; tomar, resolver y las acciones son REST.

```mermaid
sequenceDiagram
    autonumber
    actor C as Cliente
    actor A as Admin
    participant TS as TicketService
    participant MQ as ActiveMQ
    participant TL as TicketListener
    participant CS as ChatService
    participant SO as SoporteService

    C->>TS: POST /api/tickets (categoría, motivo, viaje)
    TS->>MQ: TicketProducer → tickets.nuevos
    MQ-->>TL: TicketMensaje
    TL->>TL: ticket.marcarNotificado()

    A->>TS: PATCH /api/tickets/{id}/tomar (ABIERTO → EN_CHAT)

    C->>CS: POST /api/chat/{ticketId}/mensajes
    CS->>MQ: ChatCola.enviar() → chat.p2p (destinatarioId = admin)
    A->>CS: GET /api/chat/{ticketId}/mensajes/nuevos (polling)
    CS->>MQ: recibirPendientes() con selector ticketId + destinatarioId
    CS->>CS: marcarEntregado()

    A->>SO: POST /api/soporte/tickets/{id}/cerrar-viaje (motivo)
    SO->>SO: valida admin asignado y ticket EN_CHAT
    SO->>SO: ViajeService.cerrarEnAnclaje() o cerrarEnAlmacen()
    SO->>SO: guarda AccionSoporte
    SO->>CS: enviar() mensaje al usuario
    SO->>SO: NotificacionService.crear(SOPORTE)

    A->>TS: PATCH /api/tickets/{id}/resolver (EN_CHAT → RESUELTO)
```

---

## 5. Inventario completo de funciones

Las funciones públicas de cada servicio, que son la superficie real de cada módulo.

| Módulo | Servicio | Funciones |
|---|---|---|
| auth | `AuthService` | `login()` · `refresh()` |
| usuario | `UsuarioService` | `crear()` · `registrarCliente()` · `listar()` · `obtenerPorId()` · `actualizar()` · `desactivar()` |
| usuario | `BloqueoCuentaService` | `estaBloqueado()` · `obtenerActivo()` · `desbloquear()` |
| membresia | `MembresiaService` | `crear()` · `listar()` · `obtenerPorId()` · `desactivar()` |
| membresia | `SuscripcionUsuarioService` | `contratar()` · `listarPropias()` · `cancelar()` |
| pago | `PagoService` | `crear()` · `listarPropios()` · `obtener()` · `buscarMembresiaPendiente()` · `confirmar()` · `confirmarPorPasarela()` · `rechazar()` · `buscarConPermiso()` |
| pago | `MercadoPagoService` | `habilitado()` · `iniciarCheckout()` · `procesarNotificacion()` · `sincronizar()` — salida a la API de Mercado Pago |
| estacion | `EstacionService` | `crear()` · `actualizar()` · `geocodificar()` · `listar()` · `obtenerPorId()` · `desactivar()` |
| estacion | `AnclajeService` | `agregar()` · `listarPorEstacion()` · `marcarFueraServicio()` · `habilitar()` |
| estacion | `GeocodingService` | `geocodificar()` — salida a Google Maps |
| flota | `BicicletaService` | `crear()` · `listar()` · `obtenerPorId()` · `cambiarEstadoEnAlmacen()` |
| almacen | `AlmacenService` | `crear()` · `listar()` · `obtenerPorId()` |
| logistica | `MovimientoBicisService` | `registrar()` — traslado en lote (no hay listado) |
| viaje | `ViajeService` | `iniciar()` · `finalizar()` · `obtenerActual()` · `listarPropios()` · `enCursoParaCerrar()` · `cerrarEnAnclaje()` · `cerrarEnAlmacen()` |
| strike | `StrikeService` | `generarPorExceso()` · `montoPorExceso()` · `listarPropios()` · `listarDeUsuario()` |
| notificacion | `NotificacionService` | `crear()` · `listarPropias()` · `listarNoLeidas()` · `marcarLeida()` |
| monitoreo | `UsuariosActivosService` | `inicializar()` · `incrementar()` · `decrementar()` · `obtenerActual()` · `listarHistorial()` · `guardarSnapshot()` |
| tickets | `TicketService` | `crear()` · `listarPropios()` · `listarAbiertos()` · `listarAsignados()` · `tomar()` · `resolver()` |
| tickets | `TicketProducer` / `TicketListener` | `publicarNuevo()` / `recibir()` — cola `tickets.nuevos` |
| chatP2P | `ChatService` | `enviar()` · `recibirNuevos()` · `historial()` |
| chatP2P | `ChatCola` | `enviar()` · `recibirPendientes()` — cola `chat.p2p` |
| soporte | `SoporteService` | `resumen()` · `cerrarViaje()` · `corregirViaje()` · `anularStrike()` · `confirmarPago()` · `desbloquear()` · `anclajeFueraDeServicio()` |
| saludo | `SaludoService` | `saludar()` — componente de prueba, fuera del dominio |

---

## 6. Cómo se cruza la seguridad

La seguridad no es un módulo de dominio: es una capa que atraviesa a todos, en
`com.mediconecta.seguridad`.

```mermaid
flowchart TB
    REQ["Request HTTP"] --> RL["LoginRateLimitFilter<br/>solo POST /api/auth/login<br/>5 fallos ⇒ 429"]
    RL --> JWT["JwtAuthenticationFilter<br/>valida la firma<br/>y lee el usuario de la BASE"]
    JWT --> PRE["@PreAuthorize en el controller<br/>SUPERADMIN ⊃ ADMIN / CLIENTE"]
    PRE --> OWN["El service valida la PROPIEDAD<br/>¿el recurso es de quien lo pide?"]
    OWN --> SVC["Lógica del módulo"]
```

Los cuatro controles son distintos y ninguno reemplaza a otro:

1. **Rate limit** — corta la fuerza bruta antes de tocar la base.
2. **Filtro JWT** — prueba *quién sos*. El rol y el estado salen de la base, no del
   token: degradar o dar de baja a alguien tiene efecto en el request siguiente.
3. **`@PreAuthorize`** — control por *rol*. Sirve para "esto es solo de ADMIN". Un
   `RoleHierarchy` hace que SUPERADMIN pase todo lo que pasa ADMIN.
4. **Validación de propiedad en el service** — control por *dueño*. Es lo que impide
   que un cliente lea el pago de otro, y el rol no alcanza para eso: los dos son
   CLIENTE. Está en `PagoService`, `NotificacionService`, `SuscripcionUsuarioService`,
   `UsuarioService` y `TicketService` (el viaje reportado tiene que ser propio). En
   `ChatService` y `SoporteService` es más estricta: ni siquiera un ADMIN que no tomó el
   ticket puede leer el chat ni actuar sobre el usuario.

La excepción es el webhook de Mercado Pago (`POST /api/pagos/webhook/mercadopago`):
es público porque lo llama Mercado Pago sin JWT. Lo protegen la firma `x-signature`
(HMAC-SHA256) y, sobre todo, que el backend nunca le cree al cuerpo: vuelve a pedir el
pago a la API de Mercado Pago.

---

## Módulo `reportes` (solo lectura)

Alimenta el Inicio del panel (`GET /api/reportes/resumen`) y las cinco pestañas de reportes
(`/operacion`, `/comercial`, `/soporte`, `/flota`, `/usuarios`, más `/{area}/csv`). Todo con
`@PreAuthorize("hasRole('ADMIN')")`, así que entra también el SUPERADMIN.

**Es la excepción a la regla de las flechas:** sus repositorios (`ReporteRepository` y
`ReporteNegocioRepository`) leen las entidades de viaje, pago, suscripción, tickets, strike,
soporte, flota, estación y logística directo, sin pasar por sus servicios (acoplamiento por
datos, línea punteada). Se acepta porque el módulo no escribe nada y por lo tanto no puede
saltearse ninguna regla de negocio. Si un día un reporte necesita escribir, deja de ser parte
de este módulo.

- Las consultas traen **proyecciones** (records), no entidades, y agrupan por día u hora **en
  Java** (`Agrupador`), porque `date_trunc ... at time zone` es de PostgreSQL y el perfil h2 no
  lo soporta igual.
- Los días, semanas y meses se arman con `app.reportes.zona` (Buenos Aires), nunca con la zona
  del sistema: en el contenedor es UTC y un viaje de las 22 h caería en el día siguiente.
- `incluirPrueba=false` (por defecto) deja afuera lo de las cuentas con `Usuario.esPrueba`, que
  se tilda desde el panel de Usuarios (`PATCH /api/usuarios/{id}/prueba`).
- Cada exportación CSV queda registrada en el log (`exportacion CSV: usuarioId=... area=...`).
