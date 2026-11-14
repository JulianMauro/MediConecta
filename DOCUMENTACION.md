# PeopleBikes — Documentación del sistema

Trabajo práctico de **Programación Orientada a Componentes** — Grupo 3.

Sistema de transporte público en bicicletas compartidas: el usuario retira una bicicleta de
una estación y la devuelve en cualquier otra, dentro de los límites del plan que contrató.

Este documento unifica `ALCANCE.md`, `COMPONENTES.md` y `patrones.md`, revisados contra el
código al 26/10/2026 (rama `pasarela-de-pagos`). El detalle de qué función de cada módulo
llama a cuál, con las secuencias de "devolver fuera de tiempo" y "ticket de soporte", está
en [MODULOS.md](MODULOS.md) (actualizado a la misma fecha). El manual para quien usa la app
está en [MANUAL-USUARIO.md](MANUAL-USUARIO.md).

---

## Índice

1. [Tecnologías y estructura](#1-tecnologías-y-estructura)
2. [Alcance funcional](#2-alcance-funcional)
3. [Reglas de negocio](#3-reglas-de-negocio)
4. [Arquitectura: diagrama de componentes](#4-arquitectura-diagrama-de-componentes)
5. [Patrones de diseño transversales](#5-patrones-de-diseño-transversales)
6. [Componentes de dominio](#6-componentes-de-dominio)
7. [Componentes de infraestructura](#7-componentes-de-infraestructura)
8. [Resumen de patrones por componente](#8-resumen-de-patrones-por-componente)
9. [Anexo: estructura sugerida de la presentación](#9-anexo-estructura-sugerida-de-la-presentación)

---

## 1. Tecnologías y estructura

| Pieza | Tecnología |
|---|---|
| Backend | Spring Boot 3 + Spring Security + JPA (Hibernate) |
| Base de datos | PostgreSQL 17 (o H2 en memoria con el perfil `h2`) |
| Mensajería | ActiveMQ Classic 6 (JMS): colas `tickets.nuevos` y `chat.p2p` |
| Pasarela de pagos | Mercado Pago Checkout Pro (opcional; sin token funciona en modo simulado) |
| Geocoding | Google Maps Geocoding API (opcional) |
| Frontend | React + TypeScript (Vite), servido por nginx en Docker |
| QR | `qrcode` para generarlos, `@zxing/browser` para leerlos con la cámara |

Cada componente del backend vive en `src/main/java/com/mediconecta/modulos/<componente>/` y
tiene siempre las mismas cinco capas:

| Capa | Qué hace |
|---|---|
| `controller` | Recibe el HTTP y valida el rol con `@PreAuthorize`. No tiene lógica de negocio. |
| `service` | La lógica de negocio y las transacciones (`@Transactional`). |
| `repository` | Acceso a la base (Spring Data JPA). |
| `entity` | La tabla y sus reglas (sin setters: solo métodos con nombre de acción). |
| `dto` | Lo que entra y sale por HTTP. La entity nunca se expone directo. |

Los componentes con mensajería suman un subpaquete `messaging` (`tickets`, `chatP2P`) y
`pago` suma `mercadopago` (la integración con la pasarela).

---

## 2. Alcance funcional

### Actores

| Actor | Descripción |
|---|---|
| **Cliente** | Persona registrada que contrata un plan, realiza viajes y reporta problemas. |
| **Administrador** | Gestiona la infraestructura (estaciones, flota, almacenes, traslados, planes, usuarios) y atiende los tickets de soporte. |
| **Superadmin** | Todo lo de un administrador. Reservado para el Migration Manager (todavía no implementado). Solo se crea por variables de entorno. |
| **Sistema** | Actor automático: genera cargos, penalizaciones, notificaciones y bloqueos sin intervención humana. |
| **Mercado Pago** | Sistema externo: cobra los pagos y avisa por webhook cuando se acreditan. |

Columna **Estado**: ✅ implementado · ⚠️ parcial · ❌ no implementado.

### 2.1 Usuarios y autenticación

| # | Función | Actor | Estado |
|---|---|---|---|
| F-01 | Registrarse con nombre, apellido, email, contraseña, DNI y teléfono (DNI y teléfono opcionales) | Cliente | ✅ |
| F-02 | Iniciar sesión y obtener una sesión activa (JWT) | Todos | ✅ |
| F-03 | Renovar la sesión automáticamente sin volver a ingresar credenciales | Sistema | ✅ |
| F-04 | Consultar los datos del usuario de la sesión actual | Todos | ✅ |
| F-05 | Cerrar sesión | Todos | ✅ |
| F-06 | Restringir el acceso a funciones de gestión según el rol del usuario | Sistema | ✅ |
| F-07 | Dar de baja lógica a un usuario, conservando su historial | Admin | ✅ (API; el panel no tiene el botón) |
| F-60 | Crear clientes y otros administradores desde el panel (un admin exige contraseña de 12+ caracteres con letras y números) | Admin | ✅ |
| F-61 | Impedir crear, editar o dar de baja un SUPERADMIN desde la app | Sistema | ✅ |
| F-62 | Limitar intentos de login: 5 fallidos por IP bloquean 15 minutos | Sistema | ✅ |

### 2.2 Planes de membresía

| # | Función | Actor | Estado |
|---|---|---|---|
| F-08 | Crear un plan: nombre, tipo (individual 1 día, semanal 7, mensual 30), precio, minutos por viaje, viajes por día, espera entre viajes y tarifa del minuto extra | Admin | ✅ |
| F-09 | Listar los planes existentes | Todos | ✅ |
| F-10 | Consultar el detalle de un plan | Todos | ✅ |
| F-11 | Desactivar un plan para que deje de ofrecerse, sin afectar a quienes ya lo contrataron | Admin | ✅ |
| F-12 | Comparar los planes disponibles antes de contratar (tabla comparativa) | Cliente | ✅ |

### 2.3 Suscripciones

| # | Función | Actor | Estado |
|---|---|---|---|
| F-13 | Contratar un plan, lo que genera un pago pendiente (si ya hay uno pendiente del mismo plan, se devuelve ese) | Cliente | ✅ |
| F-14 | Activar la suscripción automáticamente al confirmarse el pago, con vigencia según el tipo de plan | Sistema | ✅ |
| F-15 | Consultar el plan vigente y su fecha de vencimiento | Cliente | ✅ |
| F-16 | Consultar el historial de suscripciones y su estado | Cliente | ✅ |
| F-17 | Cancelar la suscripción activa | Cliente | ✅ |

### 2.4 Pagos

| # | Función | Actor | Estado |
|---|---|---|---|
| F-18 | Generar un pago pendiente al contratar un plan | Sistema | ✅ |
| F-19 | Generar un pago pendiente al exceder el tiempo incluido en un viaje | Sistema | ✅ |
| F-20 | Consultar los pagos propios, pendientes y confirmados | Cliente | ✅ |
| F-21 | Confirmar un pago registrando la referencia de la pasarela | Cliente / Admin | ✅ solo en modo simulado; con Mercado Pago lo confirma la pasarela |
| F-22 | Rechazar un pago pendiente | Cliente / Admin | ✅ |
| F-23 | Impedir que un usuario opere sobre pagos de otro | Sistema | ✅ |
| F-63 | Pagar con Mercado Pago Checkout Pro (redirección al sitio de MP) | Cliente | ✅ |
| F-64 | Acreditar el pago al recibir el webhook de Mercado Pago, verificando firma y consultando la API de MP | Mercado Pago / Sistema | ✅ |
| F-65 | Sincronizar el estado del pago al volver del checkout | Cliente / Sistema | ✅ |

### 2.5 Estaciones y anclajes

| # | Función | Actor | Estado |
|---|---|---|---|
| F-24 | Crear una estación con nombre, dirección, coordenadas y capacidad (las coordenadas se obtienen de Google Maps si no se pasan) | Admin | ✅ |
| F-25 | Listar y consultar estaciones | Todos | ✅ |
| F-26 | Agregar anclajes a una estación, hasta su capacidad | Admin | ✅ |
| F-27 | Marcar un anclaje como fuera de servicio | Admin | ✅ |
| F-28 | Volver a habilitar un anclaje | Admin | ✅ |
| F-29 | Desactivar una estación conservando su historial | Admin | ✅ |
| F-30 | Consultar la disponibilidad de la red: bicis para retirar y lugares para devolver, por estación (lista y mapa) | Cliente | ✅ (se calcula en el frontend a partir de los anclajes) |
| F-66 | Editar una estación y recalcular sus coordenadas desde la dirección | Admin | ✅ |

### 2.6 Flota de bicicletas

| # | Función | Actor | Estado |
|---|---|---|---|
| F-31 | Dar de alta una bicicleta con su código, ubicada en un almacén (nace `DESACTIVADA`) | Admin | ✅ |
| F-32 | Listar la flota con el estado y la ubicación de cada bicicleta | Admin | ✅ |
| F-33 | Cambiar el estado de una bicicleta que está en un almacén: disponible, en reparación o desactivada | Admin | ✅ |
| F-34 | Registrar la ubicación de cada bicicleta, que es siempre un anclaje o un almacén, nunca ambos (salvo en viaje, que no está en ninguno) | Sistema | ✅ |
| F-67 | Generar e imprimir los QR de las bicis | Admin | ✅ |

### 2.7 Almacenes

| # | Función | Actor | Estado |
|---|---|---|---|
| F-35 | Crear un almacén con nombre, dirección y capacidad | Admin | ✅ |
| F-36 | Listar y consultar almacenes | Admin | ✅ |
| F-37 | Eliminar un almacén | Admin | ❌ (no hay endpoint; coherente con la regla "nada se borra") |

### 2.8 Logística

| # | Función | Actor | Estado |
|---|---|---|---|
| F-38 | Registrar el traslado de varias bicis en un solo movimiento, entre estaciones y almacenes | Admin | ✅ |
| F-39 | Dejar traza de quién realizó cada traslado, cuándo, desde dónde y hacia dónde | Sistema | ✅ |
| F-40 | Consultar el historial de movimientos | Admin | ❌ (se guarda, pero no hay endpoint de consulta) |

### 2.9 Viajes

| # | Función | Actor | Estado |
|---|---|---|---|
| F-41 | Desbloquear una bicicleta disponible (código o QR) e iniciar un viaje | Cliente | ✅ |
| F-42 | Validar antes de iniciar: cuenta no bloqueada, sin otro viaje en curso, plan vigente, viajes diarios, espera entre viajes, bici disponible | Sistema | ✅ |
| F-43 | Consultar el viaje en curso con el tiempo que le queda | Cliente | ✅ |
| F-44 | Finalizar el viaje devolviendo la bicicleta en un anclaje libre | Cliente | ✅ |
| F-45 | Calcular la duración del viaje y determinar si excedió el tiempo incluido | Sistema | ✅ |
| F-46 | Liberar el anclaje de origen y ocupar el de destino al iniciar y finalizar | Sistema | ✅ |
| F-47 | Consultar el historial de viajes propios | Cliente | ✅ |
| F-48 | Consultar los viajes de cualquier usuario | Admin | ⚠️ solo los últimos viajes del dueño de un ticket, desde soporte |
| F-68 | Ver cuántos usuarios están en viaje ahora, y el historial por hora | Todos / Admin | ✅ (historial solo por API) |

### 2.10 Penalizaciones y bloqueo de cuenta

| # | Función | Actor | Estado |
|---|---|---|---|
| F-49 | Generar una penalización (strike) cuando un viaje excede el tiempo incluido | Sistema | ✅ |
| F-50 | Calcular el cargo por minuto extra según la tarifa del plan y emitir el pago | Sistema | ✅ |
| F-51 | Saldar la penalización automáticamente al confirmarse su pago | Sistema | ✅ |
| F-52 | Bloquear la cuenta al acumular 3 strikes activos | Sistema | ✅ |
| F-53 | Consultar las penalizaciones propias y su estado | Cliente | ✅ |
| F-54 | Consultar las penalizaciones de cualquier usuario | Admin | ✅ |
| F-55 | Registrar cada bloqueo con su motivo y fecha, como historial auditable | Sistema | ✅ |
| F-69 | Desbloquear una cuenta (queda registrado qué admin lo hizo) | Admin | ✅ |

### 2.11 Notificaciones

| # | Función | Actor | Estado |
|---|---|---|---|
| F-56 | Notificar automáticamente el exceso de tiempo, el bloqueo y las acciones de soporte | Sistema | ✅ |
| F-57 | Consultar las notificaciones propias | Cliente | ✅ |
| F-58 | Consultar solo las no leídas | Cliente | ✅ |
| F-59 | Marcar una notificación como leída | Cliente | ✅ |

### 2.12 Soporte: tickets y chat *(nuevo)*

| # | Función | Actor | Estado |
|---|---|---|---|
| F-70 | Abrir un ticket con categoría (anclaje, bici, pago, cuenta, otro), motivo y opcionalmente el viaje afectado | Cliente | ✅ |
| F-71 | Avisar a los administradores de cada ticket nuevo por la cola `tickets.nuevos` | Sistema | ✅ |
| F-72 | Listar los tickets sin tomar y los asignados, con filtro por categoría | Admin | ✅ |
| F-73 | Tomar un ticket (pasa a `EN_CHAT`) y marcarlo como resuelto | Admin | ✅ |
| F-74 | Chatear 1 a 1 entre el cliente y el admin que tomó el ticket (cola `chat.p2p`) | Cliente / Admin | ✅ |
| F-75 | Ver el resumen del dueño del ticket: plan, viaje en curso, últimos viajes, strikes, pagos pendientes, bloqueo y acciones previas | Admin | ✅ |
| F-76 | Cerrar el viaje en curso del usuario (en un anclaje, o en un almacén si la bici se rompió o se perdió), con hora real y opción de perdonar el exceso | Admin | ✅ |
| F-77 | Corregir (acortar) la hora de fin de un viaje ya cerrado; ajusta o anula el cobro | Admin | ✅ |
| F-78 | Anular un strike y su cobro sin pagar (si baja del umbral, desbloquea la cuenta) | Admin | ✅ |
| F-79 | Confirmar a mano un pago con el comprobante del usuario | Admin | ✅ |
| F-80 | Desbloquear la cuenta del usuario | Admin | ✅ |
| F-81 | Marcar fuera de servicio un anclaje reportado | Admin | ✅ |
| F-82 | Registrar cada acción de soporte con su motivo, avisarla en el chat y por notificación | Sistema | ✅ |

---

## 3. Reglas de negocio

1. **Sin plan vigente no hay viaje.** El plan define minutos incluidos, viajes por día y espera mínima entre viajes.
2. **Un viaje a la vez por usuario.**
3. **Nada se borra.** Usuarios, estaciones, planes y bicicletas se dan de baja lógica para preservar la trazabilidad con viajes y pagos históricos.
4. **Toda penalización tiene un pago asociado**, y saldarla requiere confirmarlo. Si soporte anula el strike, el pago pasa a `ANULADO` (uno ya pagado no se anula: no hay reintegros).
5. **Tres strikes activos bloquean la cuenta**, y el bloqueo impide iniciar viajes. **Pagar no desbloquea:** el bloqueo lo levanta un admin (a mano, o al anular strikes hasta quedar debajo del umbral).
6. **Una bicicleta fuera de viaje está en un anclaje o en un almacén**, nunca en los dos ni en ninguno.
7. **Cada cambio de estado relevante deja historial**, no un simple indicador (bloqueos, traslados, acciones de soporte).
8. **Un solo pago de plan pendiente por usuario.** Contratar de nuevo el mismo plan devuelve ese pago; contratar otro da 409 hasta pagarlo o rechazarlo.
9. **Los días pagados se respetan.** Si se acredita un plan teniendo otro vigente, el nuevo empieza cuando termina el actual.
10. **Un pago se confirma una sola vez** (idempotencia): los reintentos del webhook no generan dos suscripciones ni saldan dos veces.
11. **Con Mercado Pago activo, solo MP confirma pagos.** El backend nunca le cree al navegador ni al cuerpo del webhook: consulta la API de MP.
12. **Soporte solo actúa a través de un ticket:** el admin que lo tomó, mientras está `EN_CHAT`, y solo sobre datos del dueño del ticket. Las correcciones de viaje solo acortan (nunca cobran más).

---

## 4. Arquitectura: diagrama de componentes

Flecha llena = un componente **usa** a otro. Todos persisten en la base de datos (se dibuja
una sola vez para no ensuciar el diagrama).

```mermaid
flowchart TB
    FRONT["Frontend React<br/>api client · AuthContext"]

    subgraph TRANS["Transversales"]
        SEG["seguridad<br/>JWT · RateLimit · SecurityConfig"]
        WEB["web<br/>GlobalExceptionHandler"]
        PER["persistencia<br/>SincronizadorChecksDeEnums"]
        MSG["mensajeria<br/>JmsConfig"]
    end

    subgraph ACCESO["Acceso y cuenta"]
        AUTH["auth"]
        USU["usuario<br/>+ bloqueo de cuenta"]
    end

    subgraph COMERCIAL["Comercial"]
        MEM["membresia<br/>+ suscripcion"]
        PAG["pago<br/>+ mercadopago"]
    end

    subgraph INFRA["Infraestructura física"]
        EST["estacion<br/>+ anclaje"]
        FLO["flota<br/>bicicleta"]
        ALM["almacen"]
        LOG["logistica<br/>movimientos"]
    end

    subgraph OPER["Operación"]
        VIA["viaje"]
        STR["strike"]
        NOT["notificacion"]
        MON["monitoreo"]
    end

    subgraph SOP["Soporte"]
        TIC["tickets"]
        CHAT["chatP2P"]
        SOPO["soporte<br/>acciones"]
    end

    DB[("PostgreSQL<br/>DataSource Singleton")]
    MQ[["ActiveMQ<br/>tickets.nuevos · chat.p2p"]]
    GMAPS(["Google Maps<br/>Geocoding API"])
    MP(["Mercado Pago<br/>Checkout Pro"])

    FRONT -->|"HTTP + JWT"| SEG
    SEG --> AUTH
    AUTH --> USU
    USU --> SEG

    MEM --> PAG
    PAG --> MEM
    PAG --> STR
    PAG <-->|"checkout · webhook"| MP

    EST --> GMAPS
    FLO --> ALM
    LOG --> FLO
    LOG --> EST
    LOG --> ALM

    VIA --> USU
    VIA --> MEM
    VIA --> FLO
    VIA --> EST
    VIA --> STR
    VIA --> MON
    MON --> VIA

    STR --> PAG
    STR --> NOT
    STR --> USU

    TIC --> MQ
    CHAT --> MQ
    CHAT --> TIC
    SOPO --> TIC
    SOPO --> CHAT
    SOPO --> VIA
    SOPO --> PAG
    SOPO --> EST
    SOPO --> NOT
    SOPO --> USU

    WEB -.->|"atrapa errores de"| OPER
    OPER --> DB
    COMERCIAL --> DB
    INFRA --> DB
    ACCESO --> DB
    SOP --> DB
```

> Hay flechas de ida y vuelta entre módulos (por ejemplo `pago ↔ strike`), pero **no hay
> ciclos entre services**: uno llama al *service* del otro y el otro solo lee su
> *repository*. Así Spring puede construir todos los beans sin dependencias circulares.
> Ningún servicio de dominio conoce a `soporte`: soporte los usa a ellos.

El mapa de este diagrama está a nivel de función (qué método llama a cuál, y cuándo se lee
un repositorio ajeno en vez de pasar por su servicio) en [MODULOS.md](MODULOS.md).

---

## 5. Patrones de diseño transversales

Estos patrones aparecen en **todos** los componentes; en la sección 6 se indican solo los
patrones propios de cada uno.

### Singleton — base de datos y todos los beans

Spring crea **una única instancia** de cada `@Service`, `@Repository`, `@Component` y
`@Configuration` (scope `singleton`, el default) y la comparte en toda la aplicación.

- **Base de datos:** el `DataSource` (pool HikariCP) y el `EntityManagerFactory` se crean
  una sola vez al arrancar, a partir de `spring.datasource.*`. Todos los repositorios usan
  esa misma instancia.
- **Por qué:** abrir una conexión a PostgreSQL es caro. Con un único pool compartido las
  conexiones se reutilizan y se controla cuántas hay abiertas.
- Donde el Singleton es **necesario**: `UsuariosActivosService` guarda el contador de
  usuarios en viaje en un `AtomicInteger` en memoria; con dos instancias cada una tendría un
  número distinto.
- A diferencia del Singleton clásico (constructor privado + `getInstance()`), acá lo
  gestiona el contenedor, lo que permite reemplazarlo por un mock en los tests.

### Inyección de Dependencias / Inversión de Control

Todos los services y controllers reciben sus dependencias **por constructor** (sin
`@Autowired` en campos). Spring las crea y las conecta. **Por qué:** los componentes no se
instancian entre sí (`new`); ese bajo acoplamiento es la base de la programación orientada
a componentes y permite testear cada uno por separado.

### Repository (Spring Data JPA)

Cada `XxxRepository extends JpaRepository<Entidad, Long>`, sin implementación propia. Se
agregan solo los métodos derivados que tienen un consumidor concreto (ej.
`ViajeRepository.findByUsuarioIdAndFechaFinIsNull`). Para lo que cambia estado con
concurrencia hay consultas con bloqueo de fila (`findByIdParaActualizar`,
`findEnCursoParaCerrar`, `findParaOcupar`). **Por qué:** separa la lógica de negocio de cómo
se guarda.

### Proxy (dinámico)

- Spring **genera en tiempo de ejecución** la implementación de cada interfaz `Repository`.
- `@Transactional` y `@PreAuthorize` funcionan envolviendo el bean en un proxy que abre/cierra
  la transacción o verifica el rol **antes** de llegar al método real.

**Por qué:** agrega transacciones y seguridad sin mezclar ese código con la lógica de negocio.

### DTO + Static Factory Method

Los DTO son `record` inmutables. Los de salida tienen `XxxResponse.desde(entidad)`; los de
entrada validan con `jakarta.validation` (`@NotBlank`, `@Size`, `@Positive`…), nunca a mano.
**Por qué:** la entity nunca sale por HTTP (no se filtra el `passwordHash`), y la conversión
está en un solo lugar.

### Modelo de dominio rico (entity sin setters)

Las entidades tienen un constructor protegido vacío (lo pide Hibernate), un constructor
público con los datos obligatorios y métodos de negocio: `viaje.cerrar(...)`,
`bicicleta.anclarEn(anclaje)`, `strike.saldar()`, `pago.confirmar(ref)`. **Por qué:** ninguna
capa puede dejar una entidad en un estado inválido (ej. una bici con anclaje y almacén a la vez).

### Service transaccional + `ResponseStatusException`

Cada método de service es `@Transactional` (o `readOnly = true` en lecturas) y lanza
`ResponseStatusException` con el código que corresponde: 404 no encontrado, 409 conflicto de
estado o duplicado, 403 propiedad ajena, 400 dato inválido. No hay excepciones propias.

### Máquina de estados con enums guardados como texto

Los estados son enums `@Enumerated(EnumType.STRING)` y las transiciones solo las hace la
entity. **Por qué:** agregar un valor no corre el significado de los ya guardados (con
`ORDINAL` sí pasaría).

Enums: `Rol`, `EstadoDock`, `EstadoBicicleta`, `TipoMembresia`, `EstadoSuscripcion`,
`EstadoStrike`, `EstadoPago`, `ConceptoPago`, `TipoNotificacion`, `CategoriaTicket`,
`EstadoTicket`, `TipoAccionSoporte`.

> En PostgreSQL Hibernate crea cada columna enum con un `CHECK` que lista los valores, y
> `ddl-auto=update` no lo regenera. `persistencia/SincronizadorChecksDeEnums` compara al
> arrancar cada `CHECK` con el enum de Java y lo rehace si no coincide, así agregar un valor
> no necesita migración a mano.

### Orquestación entre módulos: repository ajeno para leer, service ajeno para reusar reglas

Si un flujo solo necesita cargar/guardar la entidad de otro módulo, inyecta su `Repository`
(ej. `ViajeService` usa `BicicletaRepository`). Inyecta el `Service` ajeno solo cuando hay una
regla de negocio que reusar (ej. `ViajeService` → `StrikeService.generarPorExceso` →
`PagoService.crear`). Esto evita ciclos de beans. Orquestadores: `ViajeService` (viaje),
`StrikeService` (exceso de tiempo), `SoporteService` (acciones de soporte),
`MercadoPagoService` (pasarela).

### Punto único de alta

`Pago` y `Notificacion` no se crean con `new` + `save()` desde cualquier lado:
`PagoService.crear(...)` y `NotificacionService.crear(...)` son el único alta. Mantiene el
estado inicial (`PENDIENTE`, `leida = false`) centralizado.

### Baja lógica

Ninguna entidad se elimina: se desactiva (`Usuario`, `Estacion`, `Membresia`) o cambia de
estado (`SuscripcionUsuario.cancelar()`, `Strike.anular()`, `Pago.anular()`,
`EstadoBicicleta.DESACTIVADA`).

### Historial como entidad separada

Cuando un cambio necesita auditoría (quién, cuándo, por qué) es su propia entidad y no un
booleano: `BloqueoCuenta`, `MovimientoBicis` + `MovimientoBiciItem`, `AccionSoporte`.

### Rol dentro de Usuario + jerarquía de roles

`Administrador` no es una entidad: es `Usuario` con `rol = ADMIN`. La autorización es
`@PreAuthorize("hasRole('ADMIN')")` (habilitado por `@EnableMethodSecurity`); en los
controllers enteramente administrativos (`AlmacenController`, `MovimientoBicisController`,
`SoporteController`, `BloqueoCuentaController`) va a nivel de clase. Un `RoleHierarchy` hace
que `SUPERADMIN` incluya a `ADMIN`, y `Rol.incluye()` aplica la misma regla en los chequeos
hechos a mano en los services.

### Ownership check dentro del service

Los endpoints "propios" (`/api/pagos/{id}/...`, `/api/notificaciones/{id}/leida`,
`/api/suscripciones/{id}`, `/api/usuarios/{id}`, `/api/chat/{ticketId}/...`) reciben el id del
usuario autenticado y el service lo compara con el dueño real: 403 si no coincide (salvo
ADMIN donde corresponde). En el chat, ni siquiera un ADMIN que no tomó el ticket puede leer.

---

## 6. Componentes de dominio

### 6.1 auth — Autenticación

Login, registro y renovación de tokens. **No tiene entity propia**: usa `Usuario`.

**Patrones**
- **Facade:** `AuthService.login()` esconde el `AuthenticationManager`, la búsqueda del
  usuario y la generación de los dos tokens JWT.
- **Factory Method:** `AuthResponse.de(...)` fija `tokenType = "Bearer"`.

| DTO | Atributos |
|---|---|
| `LoginRequest` | `email`, `password` |
| `RegisterRequest` | `nombre`, `apellido`, `email`, `password` (8–72), `dni`, `telefono` |
| `RefreshRequest` | `refreshToken` |
| `AuthResponse` | `accessToken`, `refreshToken`, `tokenType`, `expiraEnSegundos`, `usuario` |

**Funciones** — `AuthService`: `login()`, `refresh()`
**Endpoints** — `POST /api/auth/login`, `/register`, `/refresh` (públicos) · `GET /api/auth/me`
**Se conecta con:** `usuario`, `seguridad` (`JwtTokenProvider`).

---

### 6.2 usuario — Usuarios y bloqueo de cuenta

ABM de usuarios y el historial de bloqueos por strikes.

**Patrones**
- **Baja lógica:** `desactivar()` en vez de borrar.
- **Historial como entidad separada:** `BloqueoCuenta` (quién, cuándo, por qué, qué admin lo levantó).
- **Strategy:** la contraseña se hashea con la interfaz `PasswordEncoder`; la estrategia
  concreta (`BCryptPasswordEncoder`) se elige en `SecurityConfig`.
- **Protección del SUPERADMIN:** `UsuarioService` rechaza crear, editar o desactivar un
  SUPERADMIN, y exige contraseña fuerte (12+, letras y números) para crear un ADMIN. Cada alta
  queda en el log de auditoría con el id de quien la hizo.

**Entity `Usuario`**: `id`, `nombre`, `apellido`, `email` (único), `passwordHash`, `dni`
(único), `telefono`, `rol` (`SUPERADMIN` / `ADMIN` / `CLIENTE`), `activo`, `fechaCreacion`.
Métodos: `actualizarDatos()`, `desactivar()`.

**Entity `BloqueoCuenta`**: `id`, `usuario`, `fechaBloqueo`, `motivo`, `activo`,
`fechaDesbloqueo`, `adminDesbloqueo`. Método: `desbloquear(admin)`.

| DTO | Atributos |
|---|---|
| `UsuarioRequest` | `nombre`, `apellido`, `email`, `password`, `dni`, `telefono`, `rol` |
| `UsuarioUpdateRequest` | `nombre`, `apellido`, `dni`, `telefono`, `rol` |
| `UsuarioResponse` | `id`, `nombre`, `apellido`, `email`, `dni`, `telefono`, `rol`, `activo`, `fechaCreacion` (nunca la password) |
| `BloqueoCuentaResponse` | `id`, `usuarioId`, `fechaBloqueo`, `motivo`, `activo`, `fechaDesbloqueo` |

**Funciones**
- `UsuarioService`: `crear(creador, request)`, `registrarCliente()`, `listar()`, `obtenerPorId()`, `actualizar()`, `desactivar()`
- `BloqueoCuentaService`: `estaBloqueado()`, `obtenerActivo()`, `desbloquear()`

**Endpoints** — `POST|GET /api/usuarios`, `GET|PUT|DELETE /api/usuarios/{id}` ·
`GET /api/usuarios/{id}/bloqueo`, `POST /api/usuarios/{id}/bloqueo/desbloquear`

**Se conecta con:** `auth`, `seguridad`, `strike` (crea el bloqueo), `viaje` (consulta si está
bloqueado), `soporte` (desbloquea), `logistica` y `pago`.

---

### 6.3 membresia — Planes y suscripciones

Catálogo de planes (`Membresia`) y la contratación de un plan (`SuscripcionUsuario`).

**Patrones**
- **Enum con comportamiento:** `TipoMembresia` (`INDIVIDUAL(1)`, `SEMANAL(7)`, `MENSUAL(30)`)
  sabe cuántos días dura; la regla está en un solo lugar.
- **Baja lógica:** `Membresia.desactivar()`, `SuscripcionUsuario.cancelar()`.
- **Ownership check:** solo el dueño cancela su suscripción.
- **Contratación idempotente con bloqueo pesimista:** `contratar()` bloquea la fila del
  usuario para que un doble clic no genere dos pagos, y devuelve el pago pendiente si ya existía.

**Entity `Membresia`**: `id`, `nombre`, `tipo`, `tiempoPermitidoMinutos`, `precio`,
`tarifaMinutoExtra`, `viajesPorDia`, `tiempoEsperaMinutos`, `activa`.

**Entity `SuscripcionUsuario`**: `id`, `usuario`, `membresia`, `fechaInicio`, `fechaFin`,
`estado` (`ACTIVA` / `VENCIDA` / `CANCELADA`). Métodos: `cancelar()`, `vencer()`.
La vigencia se decide por `fechaFin` (nada pasa una suscripción a `VENCIDA` automáticamente).

| DTO | Atributos |
|---|---|
| `MembresiaRequest` | `nombre`, `tipo`, `tiempoPermitidoMinutos`, `precio`, `tarifaMinutoExtra`, `viajesPorDia`, `tiempoEsperaMinutos` |
| `MembresiaResponse` | lo anterior + `id`, `duracionDias`, `activa` |
| `SuscripcionRequest` | `membresiaId` |
| `SuscripcionResponse` | `id`, `usuarioId`, `membresiaId`, `fechaInicio`, `fechaFin`, `estado` |

**Funciones**
- `MembresiaService`: `crear()`, `listar()`, `obtenerPorId()`, `desactivar()`
- `SuscripcionUsuarioService`: `contratar()` (devuelve un `PagoResponse` pendiente), `listarPropias()`, `cancelar()`

**Endpoints** — `POST|GET /api/membresias`, `GET|DELETE /api/membresias/{id}` ·
`POST|GET /api/suscripciones`, `DELETE /api/suscripciones/{id}`

**Se conecta con:** `pago` (contratar crea un `Pago`; al confirmarse, `pago` crea la
suscripción), `usuario`, `viaje` (exige plan vigente).

---

### 6.4 pago — Pagos y pasarela Mercado Pago

Cobros de membresías y de tiempo extra. Dos modos: **simulado** (sin `MP_ACCESS_TOKEN`, el
usuario confirma con una referencia) y **Mercado Pago** (Checkout Pro).

**Patrones**
- **Punto único de alta (Factory):** `PagoService.crear()` es el único lugar donde nace un
  `Pago`. Lo usan `membresia` y `strike`.
- **Máquina de estados idempotente:** `Pago.confirmar(ref)` devuelve `false` si ya estaba
  pagado; las pasarelas reenvían la confirmación y sin esto un reintento crearía dos suscripciones.
- **Gateway / Adapter:** `MercadoPagoCliente` encapsula la API REST de MP; el resto del
  sistema no conoce su formato.
- **Facade / Orquestador:** `MercadoPagoService` arma la preferencia, procesa webhooks y
  sincroniza el retorno, reusando `PagoService.confirmarPorPasarela()`.
- **Verificación del lado del servidor:** nunca se confirma con lo que dice el navegador ni
  con el cuerpo del webhook; se consulta el pago a la API de MP (estado `approved`, monto y
  referencia externa).
- **Firma HMAC:** `FirmaWebhookMercadoPago` valida el header `x-signature` (HMAC-SHA256).
- **Ownership check:** solo el dueño o un ADMIN pueden ver/rechazar; el webhook es público.

**Entity `Pago`**: `id`, `usuario`, `viaje` (nullable), `membresia` (nullable), `concepto`
(`TIEMPO_EXTRA` / `MEMBRESIA`), `monto`, `estado` (`PENDIENTE` / `PAGADO` / `RECHAZADO` /
`ANULADO`), `fechaCreacion`, `fechaResolucion`, `referenciaPasarela`, `referenciaExterna`
(única, `PB-{id}-{uuid}`), `preferenciaId`.
Métodos: `confirmar(ref)`, `rechazar()`, `anular()`, `ajustarMonto()`,
`asegurarReferenciaExterna()`, `asociarPreferencia()`.

| DTO | Atributos |
|---|---|
| `PagoConfirmarRequest` | `referenciaPasarela` |
| `PagoResponse` | `id`, `usuarioId`, `viajeId`, `membresiaId`, `concepto`, `monto`, `estado`, `fechaCreacion`, `fechaResolucion`, `referenciaPasarela` |
| `PasarelaResponse` | `proveedor` (`MERCADO_PAGO` o simulado) |
| `CheckoutResponse` | `pagoId`, `preferenciaId`, `urlCheckout` |
| `SincronizacionPagoResponse` | `pago`, `estadoMercadoPago`, `detalleMercadoPago` |

**Funciones**
- `PagoService`: `crear()`, `listarPropios()`, `obtener()`, `buscarMembresiaPendiente()`, `confirmar()`, `confirmarPorPasarela()`, `rechazar()`
- `MercadoPagoService`: `habilitado()`, `iniciarCheckout()`, `procesarNotificacion()`, `sincronizar()`

**Endpoints** — `GET /api/pagos`, `GET /api/pagos/{id}`, `POST /api/pagos/{id}/confirmar`
(403 si MP está activo), `POST /api/pagos/{id}/rechazar`, `GET /api/pagos/pasarela`,
`POST /api/pagos/{id}/checkout`, `POST /api/pagos/{id}/sincronizar`,
`POST /api/pagos/webhook/mercadopago` (público)

**Se conecta con:** `membresia` (crea la suscripción al confirmar un plan), `strike` (salda el
strike al confirmar tiempo extra), `usuario`, `viaje`, `soporte`, Mercado Pago (externo).

---

### 6.5 estacion — Estaciones, anclajes y geocoding

**Patrones**
- **Adapter / Gateway:** `GeocodingService` traduce la respuesta de Google Maps a
  `Coordenadas(latitud, longitud)`.
- **Degradación elegante:** sin API key o si Google falla devuelve `Optional.empty()` y la
  estación se guarda igual, sin coordenadas.
- **Builder** (de librería): `RestClient.builder()` con timeouts.

**Entity `Estacion`**: `id`, `nombre`, `direccion`, `latitud`, `longitud`, `capacidad`, `activa`.
Métodos: `desactivar()`, `actualizarDatos()`, `asignarCoordenadas()`, `limpiarCoordenadas()`.

**Entity `Anclaje`**: `id`, `estacion`, `numero` (único por estación), `estado` (`LIBRE` /
`OCUPADO` / `FUERA_SERVICIO`). Métodos: `ocupar()`, `liberar()`, `marcarFueraServicio()`.

| DTO | Atributos |
|---|---|
| `EstacionRequest` | `nombre`, `direccion`, `latitud`, `longitud`, `capacidad` |
| `EstacionUpdateRequest` | `nombre`, `direccion`, `capacidad` (sin coordenadas: se recalculan) |
| `EstacionResponse` | `id`, `nombre`, `direccion`, `latitud`, `longitud`, `capacidad`, `activa` |
| `AnclajeRequest` | `numero` |
| `AnclajeResponse` | `id`, `estacionId`, `numero`, `estado` |

**Funciones**
- `EstacionService`: `crear()`, `actualizar()`, `geocodificar()`, `listar()`, `obtenerPorId()`, `desactivar()`
- `AnclajeService`: `agregar()`, `listarPorEstacion()`, `marcarFueraServicio()`, `habilitar()`
- `GeocodingService`: `geocodificar(direccion)`

**Endpoints** — `POST|GET /api/estaciones`, `GET|PUT|DELETE /api/estaciones/{id}`,
`POST /api/estaciones/{id}/geocodificar`, `POST|GET /api/estaciones/{id}/anclajes` ·
`PATCH /api/anclajes/{id}/fuera-servicio`, `PATCH /api/anclajes/{id}/habilitar`

**Se conecta con:** Google Maps, `viaje`, `logistica` y `soporte` (ocupan/liberan anclajes), `flota`.

---

### 6.6 flota — Bicicletas

**Patrones**
- **Ubicación polimórfica con dos FK nullable:** la bici está en un `anclaje` **o** en un
  `almacen`. La regla la garantizan los métodos de la entity (`anclarEn()` pone
  `almacen = null`, y viceversa).
- **Máquina de estados:** `DISPONIBLE`, `EN_VIAJE`, `DESACTIVADA`, `EN_REPARACION`.

**Entity `Bicicleta`**: `id`, `codigo` (único, el que se escanea), `estado`, `anclaje`, `almacen`.
Métodos: `retirarDeAnclaje()`, `anclarEn()`, `moverAAlmacen(almacen, estado)`.

| DTO | Atributos |
|---|---|
| `BicicletaRequest` | `codigo`, `almacenId` |
| `BicicletaEstadoRequest` | `estado` |
| `BicicletaResponse` | `id`, `codigo`, `estado`, `anclajeId`, `almacenId` |

**Funciones** — `BicicletaService`: `crear()`, `listar()`, `obtenerPorId()`, `cambiarEstadoEnAlmacen()`
**Endpoints** — `POST|GET /api/bicicletas`, `GET /api/bicicletas/{id}`, `PATCH /api/bicicletas/{id}/estado`
**Se conecta con:** `almacen`, `estacion`, `viaje`, `logistica` y `soporte` (la mueven).

---

### 6.7 almacen

Depósitos donde se guardan y reparan bicis. Solo ADMIN.

**Patrones** — CRUD con los patrones transversales; `@PreAuthorize` a nivel de clase.

**Entity `Almacen`**: `id`, `nombre`, `direccion`, `capacidad`.

| DTO | Atributos |
|---|---|
| `AlmacenRequest` | `nombre`, `direccion`, `capacidad` |
| `AlmacenResponse` | `id`, `nombre`, `direccion`, `capacidad` |

**Funciones** — `AlmacenService`: `crear()`, `listar()`, `obtenerPorId()`
**Endpoints** — `POST|GET /api/almacenes`, `GET /api/almacenes/{id}`
**Se conecta con:** `flota`, `logistica`, `soporte` (cierre de viaje en almacén).

---

### 6.8 logistica — Traslado de bicis

Movimiento en lote de bicis entre estaciones y almacenes (el camión de redistribución).

**Patrones**
- **Maestro–detalle:** `MovimientoBicis` (cabecera) + `MovimientoBiciItem` (una fila por bici).
- **Ubicación polimórfica:** origen y destino son estación **o** almacén.
- **Transaction Script / unidad de trabajo:** `registrar()` es una transacción; si una bici
  falla, no se mueve ninguna.

**Entity `MovimientoBicis`**: `id`, `admin`, `fecha`, `origenEstacion`, `origenAlmacen`,
`destinoEstacion`, `destinoAlmacen`. **Entity `MovimientoBiciItem`**: `id`, `movimiento`, `bicicleta`.

| DTO | Atributos |
|---|---|
| `MovimientoBicisRequest` | `origenEstacionId`, `origenAlmacenId`, `destinoEstacionId`, `destinoAlmacenId`, `bicicletaIds` |
| `MovimientoBicisResponse` | `id`, `adminId`, `fecha`, los 4 ids de origen/destino, `bicicletaIds` |

**Funciones** — `MovimientoBicisService`: `registrar()`
**Endpoints** — `POST /api/movimientos-bicis`
**Se conecta con:** `flota`, `estacion`, `almacen`, `usuario` (el admin).

---

### 6.9 viaje

Sacar una bici y devolverla. Es el **orquestador principal** del sistema.

**Patrones**
- **Facade / Orquestador:** el cierre coordina en una sola llamada anclaje, bici, contador de
  monitoreo y, si hace falta, el strike.
- **Validaciones encadenadas** en `iniciar()`: cuenta no bloqueada → sin viaje en curso →
  plan vigente → límite diario → tiempo de espera → bici disponible y anclada.
- **Cierre reutilizable:** `cerrarEnAnclaje()` lo usan el cliente (fin = ahora) y soporte (fin
  real, con opción de condonar el exceso); `cerrarEnAlmacen()` solo soporte (bici rota o
  perdida, queda `EN_REPARACION` o `DESACTIVADA`).
- **Bloqueo de fila** (`findEnCursoParaCerrar`, `findParaOcupar`) para que dos cierres o dos
  usuarios no tomen el mismo anclaje.

**Entity `Viaje`**: `id`, `usuario`, `bicicleta`, `anclajeOrigen`, `anclajeDestino` (null en
curso o si terminó en almacén), `membresia`, `suscripcion`, `fechaInicio`, `fechaFin`,
`excedioTiempo`, `excesoCondonado`.
Métodos: `cerrar(anclajeDestino, fin, condonarExceso)`, `corregirFin(nuevoFin)` (solo acorta),
`duracionMinutos()`.

| DTO | Atributos |
|---|---|
| `ViajeIniciarRequest` | `codigoBicicleta` |
| `ViajeFinalizarRequest` | `anclajeDestinoId` |
| `ViajeResponse` | `id`, `usuarioId`, `codigoBicicleta`, `anclajeOrigenId`, `anclajeDestinoId`, `membresiaId`, `fechaInicio`, `fechaFin`, `excedioTiempo`, `duracionMinutos` |

**Funciones** — `ViajeService`: `iniciar()`, `finalizar()`, `obtenerActual()`, `listarPropios()`,
`enCursoParaCerrar()`, `cerrarEnAnclaje()`, `cerrarEnAlmacen()`
**Endpoints** — `POST /api/viajes/iniciar`, `POST /api/viajes/finalizar`, `GET /api/viajes/actual`, `GET /api/viajes`
**Se conecta con:** `usuario`, `membresia`, `flota`, `estacion`, `strike`, `monitoreo`, `soporte`.

---

### 6.10 strike — Penalizaciones

Se genera cuando un viaje excede el tiempo del plan. Con 3 activos, se bloquea la cuenta.

**Patrones**
- **Facade / Orquestador:** `generarPorExceso()` crea el strike, calcula el monto
  (`minutos excedidos × tarifa extra`), genera el pago, notifica y evalúa el bloqueo.
- **Constante de regla de negocio:** `STRIKES_PARA_BLOQUEAR = 3`, en un solo lugar.

**Entity `Strike`**: `id`, `usuario`, `viaje`, `fechaGeneracion`, `estado` (`ACTIVO` /
`SALDADO` / `ANULADO`), `pago`. Métodos: `asociarPago()`, `saldar()`, `anular()`.

| DTO | Atributos |
|---|---|
| `StrikeResponse` | `id`, `usuarioId`, `viajeId`, `fechaGeneracion`, `estado`, `pagoId` |

**Funciones** — `StrikeService`: `generarPorExceso()`, `montoPorExceso()`, `listarPropios()`, `listarDeUsuario()`
**Endpoints** — `GET /api/strikes`, `GET /api/strikes/usuario/{usuarioId}` (ADMIN)
**Se conecta con:** `viaje`, `pago`, `notificacion`, `usuario` (crea `BloqueoCuenta`), `soporte` (anula).

---

### 6.11 notificacion

Avisos al usuario (tiempo extra, strike, bloqueo, acciones de soporte).

**Patrones**
- **Punto único de alta:** `NotificacionService.crear()` (siempre nace `leida = false`).
- **Ownership check:** solo el dueño puede marcarla como leída.

**Entity `Notificacion`**: `id`, `usuario`, `viaje` (nullable), `tipo` (`TIEMPO_EXTRA` /
`STRIKE` / `BLOQUEO` / `SOPORTE`), `mensaje`, `fechaEnvio`, `leida`. Método: `marcarLeida()`.

| DTO | Atributos |
|---|---|
| `NotificacionResponse` | `id`, `usuarioId`, `viajeId`, `tipo`, `mensaje`, `fechaEnvio`, `leida` |

**Funciones** — `NotificacionService`: `crear()`, `listarPropias()`, `listarNoLeidas()`, `marcarLeida()`
**Endpoints** — `GET /api/notificaciones`, `GET /api/notificaciones/no-leidas`, `PATCH /api/notificaciones/{id}/leida`
**Se conecta con:** `strike`, `soporte`, `usuario`, `viaje`.

---

### 6.12 monitoreo — Usuarios activos

Cuántos usuarios están en viaje ahora y el historial por hora.

**Patrones**
- **Singleton con estado:** contador `AtomicInteger` en memoria, seguro con requests concurrentes.
- **Scheduler:** `@Scheduled(cron = "0 0 * * * *")` guarda una foto por hora; `@PostConstruct`
  inicializa el contador contando los viajes en curso al arrancar.
- **Cache en memoria:** el valor en vivo no consulta la base.

**Entity `RegistroUsuariosActivos`**: `id`, `cantidad`, `timestamp`.
**DTO** `UsuariosActivosResponse`: `cantidad`, `timestamp` (factories `desde()` y `actual()`).

**Funciones** — `UsuariosActivosService`: `inicializar()`, `incrementar()`, `decrementar()`,
`obtenerActual()`, `listarHistorial()`, `guardarSnapshot()`
**Endpoints** — `GET /api/monitoreo/usuarios-activos`, `GET /api/monitoreo/usuarios-activos/historial` (ADMIN)
**Se conecta con:** `viaje`.

---

### 6.13 tickets — Reportes de problemas *(nuevo)*

El cliente reporta un problema; un admin lo toma y lo atiende por chat.

**Patrones**
- **Mensajería punto a punto (Producer / Consumer):** al crear un ticket, `TicketProducer`
  publica un `TicketMensaje` (JSON) en la cola `tickets.nuevos`; `TicketListener`
  (`@JmsListener`) lo consume y marca `fechaNotificacionAdmin`.
- **Competing Consumers:** con varias instancias del backend, la cola entrega cada mensaje a
  una sola.
- **Máquina de estados:** `ABIERTO` → `EN_CHAT` (al tomarlo) → `RESUELTO`.

**Entity `Ticket`**: `id`, `usuario`, `viaje` (nullable), `admin` (quien lo tomó),
`categoria` (`ANCLAJE` / `BICICLETA` / `PAGO` / `CUENTA` / `OTRO`), `motivo`, `estado`,
`fechaCreacion`, `fechaCierre`, `fechaNotificacionAdmin`.
Métodos: `marcarNotificado()`, `tomar(admin)`, `resolver()`.

| DTO | Atributos |
|---|---|
| `TicketRequest` | `viajeId` (opcional, tiene que ser propio), `categoria`, `motivo` |
| `TicketResponse` | `id`, `usuarioId`, `viajeId`, `adminId`, `categoria`, `motivo`, `estado`, `fechaCreacion`, `fechaCierre` |

**Funciones** — `TicketService`: `crear()`, `listarPropios()`, `listarAbiertos()`, `listarAsignados()`, `tomar()`, `resolver()`
**Endpoints** — `POST|GET /api/tickets`, `GET /api/tickets/abiertos`, `GET /api/tickets/asignados`,
`PATCH /api/tickets/{id}/tomar`, `PATCH /api/tickets/{id}/resolver` (los cuatro últimos ADMIN)
**Se conecta con:** `usuario`, `viaje`, `chatP2P`, `soporte`, ActiveMQ.

---

### 6.14 chatP2P — Chat del ticket *(nuevo)*

Chat 1 a 1 entre el dueño del ticket y el admin que lo tomó. Solo se escribe mientras el
ticket está `EN_CHAT`; el historial se puede leer después.

**Patrones**
- **Una cola compartida + Message Selector:** todas las conversaciones usan `chat.p2p`. Cada
  mensaje lleva `ticketId` y `destinatarioId` como propiedades JMS y cada destinatario lee solo
  lo suyo con un selector, sin una cola por conversación.
- **Store-and-forward con doble registro:** el mensaje se guarda en la base (`ChatMensaje`,
  historial) y viaja por la cola (entrega). Al recibirlo se marca `fechaEntrega`.
- **Sesión JMS transaccional sincronizada con la base:** lo enviado se confirma tras el commit;
  lo leído sale de la cola recién cuando el commit salió bien.
- **TTL de 1 día** en los mensajes, para que un chat abandonado no quede en el broker.
- **Polling** desde el frontend a `GET .../nuevos`.

**Entity `ChatMensaje`**: `id`, `ticket`, `remitente`, `contenido`, `fechaEnvio`, `fechaEntrega`.
Método: `marcarEntregado(fecha)`.

| DTO | Atributos |
|---|---|
| `ChatMensajeRequest` | `contenido` (1–1000) |
| `ChatMensajeResponse` | `id`, `ticketId`, `remitenteId`, `remitenteRol`, `contenido`, `fechaEnvio`, `fechaEntrega` |
| `ChatMensajeJms` | body de la cola: `mensajeId`, `ticketId`, `remitenteId`, `remitenteRol`, `destinatarioId`, `contenido`, `timestamp` |

**Funciones** — `ChatService`: `enviar()`, `recibirNuevos()`, `historial()`; `ChatCola`: `enviar()`, `recibirPendientes()`
**Endpoints** — `POST /api/chat/{ticketId}/mensajes`, `GET /api/chat/{ticketId}/mensajes/nuevos`, `GET /api/chat/{ticketId}/mensajes`
**Se conecta con:** `tickets`, `usuario`, `soporte` (le escribe al usuario), ActiveMQ.

---

### 6.15 soporte — Acciones sobre el usuario de un ticket *(nuevo)*

Lo que un admin puede resolverle a un usuario desde el chat de un ticket.

**Patrones**
- **Facade / Orquestador:** no tiene reglas propias sobre viajes, strikes o pagos; reusa las de
  cada módulo (`ViajeService`, `PagoService`, `AnclajeService`, `ChatService`, `NotificacionService`).
- **El ticket como puerta de entrada (control de acceso por capacidad):** solo el admin que
  tomó el ticket, mientras está `EN_CHAT`, y solo sobre datos del dueño del ticket.
- **Historial como entidad separada:** cada acción queda en `AccionSoporte` con su motivo.
- **Notificación doble:** cada acción deja un mensaje en el chat y una notificación `SOPORTE`.

**Entity `AccionSoporte`**: `id`, `ticket`, `admin`, `usuario`, `tipo` (`CERRAR_VIAJE` /
`CORREGIR_VIAJE` / `ANULAR_STRIKE` / `CONFIRMAR_PAGO` / `DESBLOQUEAR_CUENTA` /
`ANCLAJE_FUERA_SERVICIO`), `detalle`, `motivo`, `fecha`.

| DTO | Atributos |
|---|---|
| `CerrarViajeRequest` | `anclajeDestinoId` **o** `almacenId` + `estadoBicicleta`, `fechaFin` (null = ahora), `condonarExceso`, `motivo` |
| `CorregirViajeRequest` | `fechaFin` (solo acorta), `motivo` |
| `ConfirmarPagoSoporteRequest` | `referenciaPasarela`, `motivo` |
| `MotivoRequest` | `motivo` |
| `ResumenUsuarioResponse` | `ticketId`, `viajeDelTicketId`, `usuario`, `viajeEnCurso`, `ultimosViajes`, `plan`, `strikesActivos`, `strikesParaBloquear`, `strikes`, `pagosPendientes`, `bloqueo`, `acciones` |
| `ResultadoSoporteResponse` | `accion`, `resumen` (actualizado) |
| `ViajeSoporteResponse`, `StrikeSoporteResponse`, `AccionSoporteResponse` | vistas para el panel de soporte |

**Funciones** — `SoporteService`: `resumen()`, `cerrarViaje()`, `corregirViaje()`, `anularStrike()`,
`confirmarPago()`, `desbloquear()`, `anclajeFueraDeServicio()`
**Endpoints** (ADMIN, prefijo `/api/soporte/tickets/{ticketId}`) — `GET /usuario`,
`POST /cerrar-viaje`, `POST /viajes/{viajeId}/corregir`, `POST /strikes/{strikeId}/anular`,
`POST /pagos/{pagoId}/confirmar`, `POST /desbloquear`, `POST /anclajes/{anclajeId}/fuera-servicio`
**Se conecta con:** `tickets`, `chatP2P`, `viaje`, `strike`, `pago`, `membresia`, `usuario`,
`estacion`, `almacen`, `notificacion`.

---

### 6.16 saludo — Componente de prueba

Componente mínimo usado para validar la arquitectura de capas al inicio. Fuera del dominio.
**Entity `Saludo`**: `id`, `nombre`, `fechaCreacion` · **DTOs**: `SaludoRequest(nombre)`,
`SaludoResponse(id, mensaje)` · `POST /api/saludos`.

---

## 7. Componentes de infraestructura

### 7.1 seguridad (`com.mediconecta.seguridad`)

| Clase | Qué hace | Patrón y por qué |
|---|---|---|
| `SecurityConfig` | Cadena de filtros, CORS (no admite `*`), headers (CSP, frame-deny), `PasswordEncoder`, `AuthenticationManager`, `RoleHierarchy` | **Factory** (métodos `@Bean`) y **Singleton** |
| `LoginRateLimitFilter` | 5 logins fallidos por IP ⇒ 429 durante 15 min | **Chain of Responsibility**: si bloquea, corta la cadena |
| `JwtAuthenticationFilter` | Valida el token y carga el usuario | **Chain of Responsibility** + **Template Method** (`OncePerRequestFilter`) |
| `JwtTokenProvider` | Genera y valida access/refresh tokens (HS512) | **Builder** (`Jwts.builder()`) y **Singleton** |
| `UserPrincipal` | Representa al usuario logueado | **Adapter**: adapta `Usuario` a `UserDetails` |
| `UserDetailsServiceImpl` | Busca el usuario por email para el login | **Strategy**: implementación de `UserDetailsService` |
| `AdminInicialSeeder` | Crea el ADMIN inicial al arrancar (`ADMIN_EMAIL`/`ADMIN_PASSWORD`) | **Template Method** (`CommandLineRunner.run`) |
| `SuperadminInicialSeeder` | Crea el SUPERADMIN si `SUPERADMIN_EMAIL` está configurado (contraseña de 16+); único camino para que exista uno | **Template Method** |
| `ValidacionSecretosConfig` | En producción frena el arranque si hay secretos de desarrollo | **Observer**: escucha `ApplicationReadyEvent` |

Endpoints públicos: `/api/auth/login`, `/register`, `/refresh`, `/api/ping`,
`/actuator/health` y `POST /api/pagos/webhook/mercadopago`.

Cada request pasa por cuatro controles distintos, y ninguno reemplaza a otro:

1. **Rate limit** (`LoginRateLimitFilter`): corta la fuerza bruta antes de tocar la base.
2. **Filtro JWT**: prueba *quién sos*. Rol y estado se leen de la base, no del token, así
   que degradar o dar de baja a alguien tiene efecto en el request siguiente.
3. **`@PreAuthorize`**: control por *rol* (con la jerarquía SUPERADMIN ⊃ ADMIN).
4. **Propiedad en el service**: control por *dueño* (ver "Ownership check", sección 5).

### 7.2 mensajeria (`com.mediconecta.mensajeria`)

`JmsConfig` define un `MessageConverter` Jackson: los mensajes viajan como `TextMessage` con
JSON legible en la consola de ActiveMQ; la clase va en la propiedad `_tipo` y solo se aceptan
los paquetes listados (`tickets.messaging`, `chatP2P.messaging`) para que un mensaje ajeno no
pueda pedir instanciar cualquier clase. **Patrón:** Message Translator + lista blanca.

El broker es ActiveMQ Classic (contenedor `activemq` del `docker-compose.yml`).

### 7.3 persistencia (`com.mediconecta.persistencia`)

`SincronizadorChecksDeEnums` (ver sección 5): al arrancar, antes de atender requests, rehace
los `CHECK` de columnas enum de PostgreSQL que no coinciden con Java.

### 7.4 web (`com.mediconecta.web`)

- `GlobalExceptionHandler` — `@RestControllerAdvice` que convierte cualquier
  `ResponseStatusException` o error de validación en `{ status, message }`. Ningún controller
  tiene `try/catch`.
- `PingController` — healthcheck.

### 7.5 Base de datos

PostgreSQL (o H2 en memoria con el perfil `h2`). **Singleton:** un único `DataSource` con pool
HikariCP. `spring.jpa.open-in-view=false` para que las consultas solo ocurran dentro de los
services.

### 7.6 Frontend (React)

| Componente | Patrón y por qué |
|---|---|
| `api/client.ts` (objeto `api`) | **Facade** + **Singleton de módulo**: agrega el JWT, parsea JSON y renueva el token si vence; la promesa `refrescoEnCurso` es compartida para no disparar varios refresh a la vez |
| `api/*.ts` (estaciones, pagos, viajes, tickets, chat, soporte…) | **Service Layer**: cada archivo encapsula los endpoints de un componente del backend |
| `context/AuthContext.tsx` | **Provider / Observer**: los componentes se suscriben al estado de sesión |
| `hooks/use*.ts` (`useEstaciones`, `usePagos`, `usePasarela`, `useSuscripcion`…) | **Custom Hook**: reutilizan la carga de datos; `useEstaciones` calcula la disponibilidad que usan lista, mapa y devolución |
| `components/ProtectedRoute.tsx` | **Proxy / Guard**: sin sesión manda al login; sin el rol requerido, al inicio |
| `components/home/QrScanner.tsx` | **Adapter** sobre `@zxing/browser` (cámara → texto del QR) |
| `components/admin/QrCanvas.tsx` | Envoltorio de la API imperativa de `qrcode` sobre un `<canvas>` |
| `components/soporte/GestionUsuarioModal.tsx` | Panel de acciones de soporte sobre el usuario del ticket |
| `types/dto.ts` | Espejo de los DTO del backend (contrato entre componentes) |

---

## 8. Resumen de patrones por componente

| Componente | Patrones principales |
|---|---|
| Base de datos | **Singleton** (DataSource / pool de conexiones) |
| Todos los módulos | Inyección de Dependencias, Repository, Proxy, DTO + Factory Method, Modelo rico, Enums como texto |
| auth | Facade, Factory Method |
| usuario | Strategy (PasswordEncoder), Baja lógica, Historial como entidad |
| membresia | Enum con comportamiento, Ownership check, contratación idempotente |
| pago | Factory (punto único de alta), Máquina de estados idempotente, **Gateway/Adapter** (Mercado Pago), verificación server-side, firma HMAC |
| estacion | Adapter/Gateway (Google Maps), Builder, Degradación elegante |
| flota | Ubicación polimórfica, Máquina de estados |
| almacen | CRUD + patrones transversales |
| logistica | Maestro–detalle, Transaction Script |
| viaje | **Facade / Orquestador** |
| strike | Facade / Orquestador |
| notificacion | Factory (punto único de alta), Ownership check |
| monitoreo | **Singleton con estado**, Scheduler |
| tickets | **Producer / Consumer** (JMS punto a punto), Competing Consumers, Máquina de estados |
| chatP2P | Cola compartida + **Message Selector**, Store-and-forward, transacción JMS + base, TTL |
| soporte | **Facade / Orquestador**, Historial como entidad, acceso por capacidad (ticket) |
| seguridad | **Chain of Responsibility**, Template Method, Adapter, Strategy, Builder, Observer |
| mensajeria | Message Translator (JSON), lista blanca de tipos |
| web | Manejo centralizado de excepciones (AOP) |
| frontend | Facade, Provider/Observer, Proxy/Guard, Custom Hook, Adapter |

---

## 9. Anexo: estructura sugerida de la presentación

| Lámina | Contenido |
|---|---|
| 1 | Portada — PeopleBikes |
| 2 | Problema y propuesta |
| 3 | Actores del sistema |
| 4 | Mapa de componentes (los 16) |
| 5-7 | Flujo del cliente: contratar plan → pagar con Mercado Pago → retirar bici (QR) → devolver |
| 8 | Flujo de excepción: exceso de tiempo, penalización y bloqueo |
| 9 | Soporte: ticket → cola → chat → acciones auditadas |
| 10-11 | Funciones de administración: infraestructura, flota y logística |
| 12 | Patrones de diseño destacados |
| 13 | Reglas de negocio transversales |
| 14 | Alcance de esta etapa y próximos pasos (Migration Manager y diferencias pendientes con el código) |
