# PeopleBikes — Manual de usuario

PeopleBikes es un sistema de bicicletas compartidas: sacás una bici de cualquier estación y la
devolvés en cualquier otra que tenga un lugar libre, dentro de lo que incluye tu plan.

Este manual tiene dos partes:

- **[Parte 1 — Clientes](#parte-1--clientes):** registrarse, contratar un plan, sacar y devolver bicis, pagos y ayuda.
- **[Parte 2 — Administradores](#parte-2--administradores):** el panel de administración y la atención de tickets.

La documentación técnica está en [DOCUMENTACION.md](DOCUMENTACION.md).

---

## Antes de empezar

- La app funciona en el navegador, en la computadora o en el celular. En el celular la
  navegación queda abajo, como una barra de pestañas.
- Para **escanear el QR** de una bici con la cámara, la página tiene que estar abierta por
  `https://` (o `localhost`). Si no, igual podés tipear el código de la bici.
- Arriba de todo se ve, en vivo, **cuántas personas están andando en bici ahora** en toda la red.

---

# Parte 1 — Clientes

## 1. Crear una cuenta e ingresar

### Registrarse

1. En la pantalla de ingreso tocá **Registrate**.
2. Completá **Nombre**, **Apellido**, **Email** y **Password** (entre 8 y 72 caracteres).
   **DNI** y **Teléfono** son opcionales.
3. Tocá **Registrarme**. Entrás directamente con tu cuenta nueva.

### Ingresar

1. Escribí tu **Email** y **Password** y tocá **Ingresar**.
2. La sesión se renueva sola mientras uses la app; no hace falta volver a ingresar a cada rato.

> Si te equivocás 5 veces seguidas, el ingreso queda bloqueado por 15 minutos desde esa
> conexión. Esperá y volvé a intentar.

### Cerrar sesión y apariencia

En **Mi cuenta → Ajustes** está el botón **Cerrar sesión** y las opciones de **Apariencia**
(estilo de la app).

---

## 2. Las pantallas

| Pestaña | Para qué sirve |
|---|---|
| **Inicio** | Desbloquear una bici y, durante el viaje, ver el tiempo que te queda y devolverla. |
| **Mapa** | Ver dónde está cada estación y cuántas bicis y lugares libres tiene. |
| **Estaciones** | La misma información en lista, con buscador. |
| **Planes** | Comparar los planes y contratar uno. |
| **Tickets** | Reportar un problema y chatear con un administrador. |
| **Mi cuenta** | Tu plan, pagos, strikes, avisos, historial de viajes y ajustes. |

---

## 3. Contratar un plan

**Sin un plan vigente no podés sacar una bici.** Cada plan define:

| Atributo | Qué significa |
|---|---|
| Duración | Individual (1 día), Semanal (7 días) o Mensual (30 días), contados desde que se acredita el pago. |
| Minutos por viaje | Tiempo incluido en cada viaje. Si te pasás, se cobra tiempo extra. |
| Viajes por día | Cuántas bicis podés sacar por día. |
| Espera entre viajes | Cuánto tenés que esperar desde que devolvés una bici hasta sacar otra. |
| Precio | Lo que pagás al contratar. |
| $/min extra | Lo que se cobra por cada minuto que te pasás del tiempo incluido. |

Pasos:

1. Entrá a **Planes** y compará la tabla (en el celular, los planes aparecen uno debajo del otro).
2. Tocá **Contratar _nombre del plan_**. Se genera un **pago pendiente**.
3. Pagalo (ver [Pagar](#4-pagar)). Apenas se acredita, el plan queda **vigente**.

Para tener en cuenta:

- Si ya tenés un plan vigente, no podés contratar otro: primero cancelá el actual desde
  **Mi cuenta → Suscripción**.
- Si tenés un pago de plan sin pagar, el botón de ese plan pasa a decir **Pagar _plan_** y
  los demás quedan deshabilitados hasta que lo pagues o lo rechaces.

---

## 4. Pagar

Los pagos están en **Mi cuenta → Pagos**. Hay dos tipos:

- **MEMBRESIA:** el precio de un plan que contrataste.
- **TIEMPO_EXTRA:** el cargo por haberte pasado del tiempo en un viaje.

Cada pago pendiente tiene dos botones: pagar o **Rechazar**.

### Con Mercado Pago

1. Tocá **Pagar con Mercado Pago**. Se abre el sitio de Mercado Pago.
2. Pagá con tarjeta, dinero en cuenta o efectivo. Tus datos de pago **nunca** pasan por
   PeopleBikes.
3. Al terminar volvés a la pantalla **Resultado del pago**:
   - **Aprobado:** el plan ya está activo (o el cargo de tiempo extra saldado). Podés tocar
     **Ir a desbloquear una bici**.
   - **En proceso:** Mercado Pago todavía lo está acreditando (por ejemplo, pago en efectivo).
     Se activa solo cuando se acredite; **no pagues dos veces**.
   - **Rechazado:** tocá **Intentar de nuevo** para pagar con otro medio.

> Si pagaste y el pago sigue figurando pendiente, esperá unos minutos. Si Mercado Pago lo
> aprobó y no se acreditó, abrí un ticket de categoría **Cobro o pago** con el número de
> operación (ver [Ayuda y tickets](#9-ayuda-y-tickets)).

### Modo simulado

Si la app no está conectada a Mercado Pago (ambiente de prueba), el botón dice **Pagar** y
el pago se confirma en el momento.

### Rechazar un pago

**Rechazar** cancela un pago pendiente. Sirve, por ejemplo, para descartar un plan que
contrataste por error y poder elegir otro. Si rechazás un cargo de **tiempo extra**, el
strike sigue activo.

---

## 5. Encontrar una bici: Mapa y Estaciones

- **Mapa:** tocá un pin (o una estación de la lista) para ver cuántas **bicis disponibles** y
  **lugares libres** tiene. En el celular el detalle sube desde abajo.
- **Estaciones:** lista con barra de disponibilidad. Podés buscar por nombre o dirección,
  filtrar **Solo estaciones con bicis** y tocar **Ver anclajes** para ver cada lugar (con bici,
  libre o fuera de servicio).
- **Actualizar** vuelve a pedir los datos.

---

## 6. Sacar una bici

1. Andá a **Inicio**.
2. **En el celular:** tocá **Escanear el QR de la bici** y apuntá la cámara al QR pegado en la
   bici. La primera vez el navegador te pide permiso para usar la cámara.
   **En la computadora o sin cámara:** escribí el **Código de la bici** (por ejemplo `BICI-001`).
3. Tocá **Desbloquear**. Si todo está bien, aparece *"Bici desbloqueada. Empezó tu viaje."*

La app verifica, en este orden, que:

| Control | Mensaje si falla |
|---|---|
| Tu cuenta no esté bloqueada | "la cuenta esta bloqueada" |
| No tengas otro viaje en curso | "ya tenes un viaje en curso" |
| Tengas un plan vigente | "no tenes un plan activo: contrata uno desde Mi cuenta…" |
| No hayas usado todos los viajes del día | "ya usaste los N viajes de hoy que incluye tu plan" |
| Haya pasado la espera entre viajes | "tenes que esperar N minuto(s) mas…" |
| La bici exista, esté disponible y anclada | "bicicleta no encontrada" / "la bicicleta no esta disponible" |

---

## 7. Durante el viaje y al devolver la bici

Mientras viajás, **Inicio** muestra:

- **El tiempo que te queda** del plan (o cuánto te pasaste), con un anillo que se va consumiendo.
- La bici que tenés.
- El formulario para devolverla.

Para devolver:

1. Elegí la **Estación**. El desplegable ya te dice cuántos lugares libres tiene cada una.
2. Elegí un **Anclaje** libre.
3. Tocá **Devolver bici**.

Si te pasaste del tiempo, al devolver verás *"Excediste el tiempo permitido"* y se genera un
**strike** con su cargo (ver la sección siguiente).

> Si no podés anclar la bici (el anclaje no traba, la bici se rompió, etc.), **no la dejes
> sin devolver**: abrí un ticket de categoría **Problema al anclar o devolver** o
> **Bici con falla**. Un administrador puede cerrar el viaje por vos con la hora real de
> llegada y, si corresponde, perdonar el exceso.

---

## 8. Mi cuenta

En el celular, arriba hay atajos a cada sección.

| Sección | Qué muestra |
|---|---|
| **Suscripción** | Tu plan vigente y su vencimiento, el historial de planes y el botón **Cancelar** del plan activo. |
| **Pagos** | Todos tus pagos, con **Pagar** / **Rechazar** en los pendientes. |
| **Strikes** | Tus penalizaciones y su estado. |
| **Notificaciones** | Avisos del sistema (tiempo extra, bloqueo, acciones de soporte). Tocá **Marcar leída**. Arriba hay un resumen de cuántos strikes te quedan antes del bloqueo. |
| **Historial de viajes** | Inicio, duración y si excediste el tiempo. |
| **Ajustes** | Apariencia y **Cerrar sesión**. |

### Strikes y bloqueo de cuenta

- Cada viaje que se pasa del tiempo incluido genera **un strike** y **un pago de tiempo
  extra** (minutos excedidos × $/min extra del plan).
- Cuando pagás ese cargo, el strike queda **SALDADO**.
- Con **3 strikes activos** (sin pagar) la cuenta se **bloquea** y no podés sacar bicis.
- **Pagar los cargos no desbloquea la cuenta automáticamente.** Pagalos y después abrí un
  ticket de categoría **Cuenta o plan** pidiendo el desbloqueo.
- Si un strike fue por una falla del sistema (por ejemplo, el anclaje no trababa), reportalo
  por ticket: soporte puede **anularlo** junto con su cobro.

---

## 9. Ayuda y tickets

En **Tickets** podés reportar cualquier problema y hablar con un administrador.

### Abrir un ticket

1. En **Reportar un problema** elegí la categoría:
   - Problema al anclar o devolver
   - Bici con falla
   - Cobro o pago
   - Cuenta o plan
   - Otro
2. Si el problema fue en un viaje, asocialo (solo podés elegir viajes tuyos).
3. Describí qué pasó (ej. *"no puedo anclar la bici, el anclaje no traba"*) y tocá **Enviar ticket**.

### Seguir un ticket

En **Mis tickets** cada ticket tiene un estado:

| Estado | Qué significa |
|---|---|
| **Esperando admin** | Todavía nadie lo tomó. El chat se habilita cuando un administrador lo tome. |
| **En atención** | Un administrador lo tomó: podés escribirle por el chat y él te responde. |
| **Resuelto** | El administrador lo cerró. Ya no se puede escribir, pero el historial queda visible. |

Todo lo que el administrador haga sobre tu cuenta (cerrar un viaje, anular un strike,
confirmar un pago, desbloquear) te llega como mensaje en el chat y como notificación.

---

# Parte 2 — Administradores

Las cuentas de administrador las crea otro administrador desde el panel (o el sistema al
instalarse). Un administrador ve, además de todo lo anterior, el botón **Admin** en la barra
superior y una versión distinta de **Tickets**.

## 10. Panel de administración

El panel (**Admin**) está ordenado por grupos:

| Grupo | Sección | Para qué |
|---|---|---|
| Infraestructura | **Estaciones** | Altas, anclajes y bajas |
| | **Almacenes** | Depósitos de la flota |
| Flota | **Bicicletas** | Estado y ubicación |
| | **Movimientos** | Traslados en lote |
| | **Generar QR** | Stickers para las bicis |
| Comercial | **Membresías** | Planes que se ofrecen |
| Cuentas | **Usuarios** | Altas de clientes y admins |

### Orden recomendado para poner en marcha la red

1. Crear un **almacén**.
2. Crear las **estaciones** y agregarles **anclajes**.
3. Dar de alta las **bicicletas** (nacen *Desactivadas* dentro de un almacén).
4. **Mover** las bicis del almacén a las estaciones (quedan disponibles al anclarse).
5. Imprimir los **QR** y pegarlos en las bicis.
6. Crear al menos una **membresía**.

### Estaciones

- **Nueva estación:** nombre, dirección y capacidad (cantidad máxima de anclajes; después no
  se pueden agregar más que eso). Las coordenadas del mapa se calculan solas desde la dirección.
- **Editar estación:** si cambiás la dirección, las coordenadas se recalculan.
- **Recalcular desde la dirección:** reintenta ubicarla en el mapa si no tiene coordenadas.
- **Agregar anclaje:** un número que no se repita dentro de la estación.
- Cada anclaje tiene **Fuera de servicio** / **Habilitar**.
- Dar de baja una estación la desactiva; su historial se conserva.

### Almacenes

**Nuevo almacén:** nombre, dirección y capacidad. Ahí entran las bicis nuevas y las que se
retiran para reparar. Los almacenes no se eliminan.

### Bicicletas

- **Nueva bicicleta:** el **Código** es el que el cliente escanea o tipea (ej. `BICI-001`), y
  el **Almacén** donde queda guardada.
- La tabla muestra el estado (*Disponible*, *En viaje*, *En reparación*, *Desactivada*) y la
  ubicación (anclaje o almacén).
- El estado se puede cambiar solo cuando la bici está en un almacén.

### Movimientos (mover bicis en lote)

1. Tocá **Mover bicis**.
2. Elegí el **tipo y lugar de origen** (almacén o estación) y el **tipo y lugar de destino**.
3. Marcá las bicis (solo se listan las que están en el origen elegido).
4. Tocá **Mover**. Si alguna bici no se puede mover, no se mueve ninguna. Queda registrado
   quién hizo el traslado y qué bicis movió.

Al llegar a una estación cada bici ocupa un anclaje libre y queda *Disponible*; al llegar a
un almacén queda *Desactivada*.

### Generar QR

- Elegí una bici de la lista (evita errores de tipeo) o escribí un **Código manual** para una
  bici que todavía no está cargada.
- **Imprimir planilla** genera una hoja con los QR de todas las bicis. Si no se abre, revisá que
  el navegador no esté bloqueando ventanas emergentes.

### Membresías

**Nueva membresía:** nombre, duración (Individual 1 día / Semanal 7 / Mensual 30), minutos por
viaje, viajes por día, espera entre viajes (0 = sin espera), precio y $/min extra.
**Desactivar** deja de ofrecer el plan; quienes ya lo tienen lo conservan.

### Usuarios

- **Nuevo usuario:** nombre, apellido, email, teléfono, rol y contraseña.
  - **Cliente:** mínimo 8 caracteres.
  - **Admin:** mínimo 12 caracteres, con letras y números. Es el único lugar donde se crea un admin.
  - Pasale la contraseña a la persona por un canal privado.
- **Ocultar / Mostrar** solo esconde la fila en tu navegador (por ejemplo, cuentas de prueba);
  no modifica la cuenta.
- La cuenta **Superadmin** no se crea ni se modifica desde el panel.

---

## 11. Atender tickets

En **Tickets**, el administrador ve tres listas (con filtro por categoría):

| Lista | Contenido |
|---|---|
| **Sin tomar** | Tickets esperando, del más viejo al más nuevo. Botón **Tomar**. |
| **En atención** | Los que tomaste vos y siguen abiertos. |
| **Resueltos** | Los que ya cerraste. |

1. **Tomar** un ticket abre el chat con el usuario. Solo vos (el admin que lo tomó) podés
   leerlo y escribir.
2. Conversá con el usuario para entender el problema.
3. Tocá **Gestionar usuario** para ver su estado y actuar (ver abajo).
4. Al terminar, **Marcar como resuelto**. El chat se cierra para los dos.

### Gestionar usuario

Muestra arriba el estado del usuario del ticket: cuenta activa o bloqueada, plan vigente y
vencimiento, viaje en curso, últimos viajes, strikes, pagos pendientes y las acciones de
soporte ya hechas. Debajo, solo las acciones que aplican.

**Todas las acciones piden un motivo**, quedan registradas y le llegan al usuario por el chat
y como notificación.

| Acción | Cuándo usarla |
|---|---|
| **Cerrar el viaje** | El usuario no pudo devolver la bici. Elegí un anclaje libre de destino, **o** mandá la bici a un almacén como *En reparación (rota)* o *Desactivada (robo o accidente)*. Podés indicar la hora real de llegada y **perdonar el exceso** (no se genera strike ni cobro). |
| **Corregir la hora de fin** | El viaje ya se cerró, pero más tarde de lo real. Solo se puede **acortar**; si baja el exceso, se ajusta o anula el cobro. |
| **Anular strike y su cobro** | El exceso fue culpa del sistema. Si el usuario queda por debajo de 3 strikes activos, la cuenta se desbloquea sola. Un cobro ya pagado no se anula. |
| **Confirmar pago** | El usuario pagó y no se acreditó. Cargá el número de operación de la pasarela como comprobante. |
| **Desbloquear** | La cuenta está bloqueada y corresponde habilitarla (por ejemplo, ya pagó sus cargos). |
| **Anclaje fuera de servicio** | El usuario reportó un anclaje que no funciona. |

---

## 12. Problemas frecuentes

| Problema | Qué hacer |
|---|---|
| La cámara no abre al escanear | Dale permiso de cámara al navegador, cerrá otras apps que la usen, o tipeá el código. Por `http://` (sin la "s") el navegador no permite la cámara. |
| "la bicicleta no esta disponible" | La bici está en uso, en reparación o no está anclada. Probá con otra. |
| "no tenes un plan activo" | Contratá y pagá un plan en **Planes**. |
| No hay lugares libres para devolver | Elegí otra estación; el desplegable muestra cuántos lugares libres tiene cada una. Si no hay ninguna cerca, abrí un ticket. |
| Pagué y el plan no se activó | Esperá unos minutos (Mercado Pago puede tardar). Si sigue pendiente, abrí un ticket **Cobro o pago** con el número de operación. |
| "ya tenes un pago pendiente por el plan…" | Pagá o rechazá ese pago en **Mi cuenta → Pagos** antes de contratar otro plan. |
| Mi cuenta está bloqueada | Pagá los cargos de tiempo extra pendientes y abrí un ticket **Cuenta o plan** pidiendo el desbloqueo. |
| No puedo ingresar después de varios intentos | Esperá 15 minutos. |
