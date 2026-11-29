# PeopleBikes — Qué falta para la entrega final (07/12)

Relevamiento del 29/11/2026 sobre la rama `panel-admin-completo` (commit `218042d`).
Todo lo marcado como **medido** se corrió hoy. Lo marcado **sin verificar** no se pudo
revisar desde el repo (Jira, PDF de criterios).

Fuentes: texto del 3er checkpoint / entrega final (criterios de testing) y la consigna
general `TP_Integrador_DesarrolloAplicacionesII.docx` (Sección 6). **Falta conseguir el PDF
de "Criterios de Testing"** con la condición G que no figura en el texto y los umbrales
completos de los ejes A–E.

> ⚠️ **Fechas contradictorias:** la consigna general dice Entrega Final el 21/12 en el
> cronograma y el 30/11 en el detalle; el texto de testing dice checkpoint 30/11 y final
> 07/12. Confirmar con la cátedra por Teams.

> Recordatorio: G1 a G9 son eliminatorias. Si falla una sola, la entrega queda desaprobada,
> sin importar cómo estén los ejes A a E.

---

## 0. Estado verificado hoy

| Qué | Resultado |
|---|---|
| Copia limpia del último commit compila (backend + front) | ✅ (antes de `218042d` **no compilaba**: faltaban los archivos de `reportes`) |
| `docker compose up -d --build` levanta los 5 contenedores | ✅ postgres, activemq, backend, frontend, pgadmin en *healthy* |
| Login admin, `/auth/me`, estaciones, bicis, planes, usuarios, reportes, tickets, sistema | ✅ 200 |
| Registro de cliente + login | ✅ 201 / 200 |
| Ticket nuevo → cola `tickets.nuevos` → listener lo marca notificado | ✅ |
| Sin token / token falso → 401; cliente pidiendo `/usuarios` (BFLA) → 403 | ✅ |
| Front en `http://localhost` muestra el login | ✅ |
| **Broker apagado → crear ticket** | ❌ **500 a los 30 s y el ticket se pierde** (rollback) |
| `mvnw test` | ⚠️ 172 tests, 1 error: `contextLoads` necesita PostgreSQL levantado |
| Cobertura capa de negocio (`*.service*`) | ❌ **56,9 % líneas / 42,5 % ramas** (meta 80 / 70) |
| `npm run lint` | ⚠️ 4 warnings (refs en render, `Date.now` en render) |

Quedaron dos cuentas de prueba creadas por el smoke test (`qa…@test.com`, ids 64 y 65)
y tres tickets (41, 43). Se pueden marcar como cuenta de prueba desde el panel de Usuarios.

---

## 0.b Checklist obligatorio de la consigna general (Sección 6 del TP Integrador)

Aplica sin excepción, incluido un dominio propio como PeopleBikes.

| Requisito | Estado | Qué falta |
|---|---|---|
| ≥ 6 componentes de negocio con interfaz explícita y documentada | ✅ | `COMPONENTES.md` / `MODULOS.md` |
| ≥ 1 componente **stateful** y 1 **stateless**, justificados por escrito | ❌ | Ningún documento lo menciona. Candidatos: stateful = el viaje en curso (bici tomada, tiempo corriendo) o el rate limit de login en memoria; stateless = los services REST con JWT. Mostrar evidencia del ciclo de vida que gestiona el contenedor (`@PostConstruct` / `@PreDestroy`, scope del bean). |
| Capas presentación / negocio / datos en cada componente | ✅ | controller / service / repository |
| ≥ 3 patrones de diseño justificados | ✅ | `patrones.md` |
| **≥ 1 integración SOAP con su WSDL** (sistema externo legado) | ❌ | No existe. Ya era obligatoria en el 2.º parcial (09/11). Ver §2. Idea de dominio: sistema legado municipal de habilitación de estaciones, o validación de identidad/DNI de un registro público. |
| ≥ 1 integración REST con partner moderno | ✅ | Mercado Pago (y Google Geocoding) |
| Cola punto a punto | ✅ | `tickets.nuevos` (y `chat.p2p`) |
| **Tópico publicación/suscripción** | ❌ | `viaje.eventos` está en la configuración pero nadie publica ni se suscribe. Publicar "viaje finalizado" con ≥ 2 suscriptores (ej.: notificaciones/strikes y taller por viajes acumulados). Necesita `setPubSubDomain(true)` en su listener factory. |
| Seguridad declarativa por rol en ≥ 2 operaciones | ✅ | `@PreAuthorize` |
| Transacciones declarativas en un flujo crítico de varios pasos | ✅ | `@Transactional` (contratar → pagar → activar suscripción). Preparar la explicación de qué pasa ante una falla a mitad. |
| Stack consistente y justificado | ✅ | Spring Boot |
| Git incremental con **participación visible de todos** | ⚠️ | Hoy: AgusPuli 27, Claude 5, Julián Mauro 2 commits. Que cada integrante commitee su parte con su usuario. |
| Declaración de uso de IA en cada entrega obligatoria | ❌ | Ver G "Declaración de uso de IA". |
| Documentación final consolidada (10–15 páginas) | ⚠️ | Hay mucha documentación suelta; falta el documento final en PDF con arquitectura, decisiones, patrones, integración, aprendizajes, trabajo futuro y la reflexión "qué cambiaríamos". |

Puntos extra opcionales (Sección 7): resiliencia ante caída de un externo, un componente
en otra tecnología, escalado horizontal bajo carga, ≥ 2 ADR.

---

## 1. Condiciones G1–G9 (eliminatorias)

El texto de la consigna lista 8 condiciones para "G1 a G9": **falta identificar una en el PDF**.

| # | Condición | Estado | Qué falta |
|---|---|---|---|
| G? | **Build reproducible con un solo comando** | ⚠️ | Funciona `docker compose up --build`, pero hay que probarlo desde un **clon limpio en otra PC** (sin `.env` ni `node_modules`) y documentarlo en el README como *el* comando. Verificar que sin `.env` arranque con los defaults. |
| G? | **Tag `v1.0-final` en `main`** | ❌ | `main` está ~31 commits atrás. Hay que mergear `panel-admin-completo` a `main` (PR), y al final `git tag v1.0-final && git push origin v1.0-final` **antes del turno**. |
| G? | **Pipeline de CI en verde** | ❌ | No existe `.github/workflows/`. Ver §3. |
| G? | **Jira al día** | sin verificar | QA designado, todas las historias/defectos con estado real, sprint de cierre. |
| G? | **Sin secretos en el historial** | ✅ preliminar | Búsqueda por patrones (Google, MP, tokens, claves privadas) sin hallazgos. Falta correr **gitleaks** sobre todo el historial y dejarlo en el CI. Ojo: los *defaults* de desarrollo (`JWT_SECRET` en `application.properties`, `admin1234`) pueden ser marcados por gitleaks/Sonar: sacarlos del código o justificarlos con allowlist. |
| G? | **Demo en vivo** | ❌ | Guion escrito, datos cargados (`docker/datos-reportes.sql`), plan B si falla Internet (Mercado Pago simulado, Maps sin key). Ensayarla cronometrada. |
| G? | **Declaración de uso de IA** | ❌ | Documento `DECLARACION-USO-IA.md`: herramientas, para qué partes, cómo se revisó. Hay commits con autor Claude en el historial: tiene que coincidir. |
| G? | **Informe honesto** | ❌ | Informe final con los números reales (cobertura, mutation, p95, ZAP, Lighthouse), lo que no se llegó y los defectos abiertos. |

---

## 2. Integraciones y resiliencia (pedidas desde el 3er checkpoint)

| Requisito | Estado | Qué falta |
|---|---|---|
| **SOAP con sistema legado** | ❌ No existe | Cliente SOAP (Spring WS o JAX-WS) contra el legado que indique la consigna. Si el legado no lo provee la cátedra, un mock SOAP en un contenedor más del compose. |
| ↳ Manejo de **SOAP Fault** | ❌ | Traducir el Fault a un error de negocio + test. |
| ↳ **Protección XXE** | ❌ | Parser XML con DTD y entidades externas deshabilitadas (`disallow-doctype-decl`) + test con payload XXE que debe fallar. |
| **REST con sistema moderno** | ⚠️ | Hay Mercado Pago y Google Geocoding. Confirmar si la consigna pide un sistema específico. |
| **Mensajería** | ⚠️ | Colas `tickets.nuevos` y `chat.p2p` funcionan. El tópico `viaje.eventos` está configurado pero nadie publica: implementarlo o sacarlo. |
| **Timeout 5 s con fallback** | ⚠️ | Geocoding: 3 s conexión / 5 s lectura con fallback ✅. **Mercado Pago: 15 s de lectura** → bajar a 5 s y definir fallback (pago queda pendiente + reintento). Agregar Resilience4j (`TimeLimiter` + `CircuitBreaker`) o justificar el `RestClient` con timeouts. Test con WireMock que demore 6 s. |
| **Consumidores idempotentes** | ❌ | `TicketListener` no registra mensajes procesados. Tabla `mensaje_procesado(message_id)` con PK única y chequeo antes de procesar; test que entregue dos veces el mismo mensaje. |
| **DLQ** | ❌ | Configurar `RedeliveryPolicy` (máx. N reintentos) y DLQ por cola (`DLQ.tickets.nuevos`); test con mensaje venenoso que termine en la DLQ. |
| **Broker apagado sin perder mensajes** | ❌ **medido** | Hoy: 500 a los 30 s y se pierde el ticket. Solución: **Transactional Outbox** (guardar el mensaje en una tabla en la misma transacción y publicarlo con un `@Scheduled` que reintenta). Además: volumen para `/opt/apache-activemq/data` en el compose (hoy un `down` borra los mensajes pendientes) y bajar el timeout de conexión al broker. |
| **Idempotency-Key** en la API | ❌ | En los POST críticos (contratar plan, crear pago, iniciar viaje, crear ticket): header `Idempotency-Key`, tabla con clave + hash del body + respuesta, devolver la misma respuesta si se repite y 422/409 si cambia el body. |
| **ETag** en la API | ❌ | `ETag` en GET de recursos (estación, plan, usuario) y `If-Match` en PUT/PATCH → 412 si cambió. `@Version` en las entidades. Como mínimo `ShallowEtagHeaderFilter` para los GET. |
| **Errores en Problem Details** | ❌ | Hoy hay 3 formatos distintos: `{status,message}` (GlobalExceptionHandler), `{timestamp,status,error,path}` (default de Spring) y `{error}` (429 del rate limit). Pasar todo a `ProblemDetail` (`application/problem+json`), incluido el 429, el 401/403 de seguridad y los errores de validación. **Ojo:** el front lee `message`: actualizar `frontend/src/api/client.ts` para leer `detail`. |
| **IA a través de su gateway** | ❌ No existe | Definir la funcionalidad (ej.: asistente de tickets que sugiere categoría/respuesta, o resumen de reportes). Toda llamada al modelo por **un gateway propio** (un servicio/módulo que centraliza key, timeout, límites, logging, filtro de datos personales y fallback). La key solo en variable de entorno. |

---

## 3. CI (G de CI en verde + reportes)

No hay pipeline. Crear `.github/workflows/ci.yml` con:

1. Backend: `./mvnw verify` con **H2 o Testcontainers** (hoy `contextLoads` falla sin PostgreSQL: anotarlo con `@ActiveProfiles("h2")` o usar Testcontainers).
2. **JaCoCo** en el `pom.xml` con `check` que falle debajo de 80 % líneas / 70 % ramas sobre los paquetes de negocio, y el reporte publicado como artefacto.
3. **PIT** (`pitest-maven`) sobre los services con `mutationThreshold=60`.
4. **SonarCloud** con Quality Gate (necesita `SONAR_TOKEN` como *secret* del repo, nunca en el código).
5. Front: `npm ci && npm run lint && npm run build`.
6. **gitleaks** sobre el historial.
7. Opcional pero útil: `docker compose build` para probar el build de un comando.

---

## 4. Ejes A–E (umbrales medidos en vivo por la cátedra)

| Criterio | Meta | Hoy | Qué falta |
|---|---|---|---|
| Cobertura negocio — líneas | ≥ 80 % | **56,9 %** | Tests de los services sin cubrir: `operacion`, `mantenimiento`, `logistica`, `estacion`, `flota`, `cupon`, `admin`, `reportes`. Priorizar los de menor cobertura en el reporte de JaCoCo. |
| Cobertura negocio — ramas | ≥ 70 % | **42,5 %** | Casos de error y bordes (estados inválidos, permisos, montos, fechas). |
| Mutation score | ≥ 60 % | sin medir | Configurar PIT; matar mutantes con asserts más específicos. |
| Sonar Quality Gate | aprobado | sin medir | Configurar SonarCloud; resolver bugs, vulnerabilidades, hotspots y duplicación. |
| Carga: p95 | < 500 ms | sin medir | Script **k6** o JMeter sobre login, listado de estaciones, iniciar/finalizar viaje, reportes. Guardar el reporte. Atención: `spring.jpa.show-sql=true` en el perfil por defecto y el pool de 10 conexiones. |
| Seguridad en vivo | ver abajo | parcial | |
| Testing de la IA | sí | no existe | Tests del gateway con el modelo mockeado, casos de timeout/fallback, prompt injection, no filtrar datos personales, respuesta inválida del modelo. |
| Responsive + Lighthouse accesibilidad | ≥ 90 | sin medir | Correr Lighthouse en login, home, mapa, cuenta, panel admin (desktop y mobile). Revisar contraste del fondo de rayas, `label` en inputs, `alt`, foco visible. |

### Seguridad en vivo

| Prueba | Estado | Qué falta |
|---|---|---|
| BOLA / IDOR | ✅ cubierto en SEC-01..10 (19/10) | Re-correr `seguridad/tests-seguridad.mjs` sobre la versión final y sumar los endpoints nuevos (reportes, cupones, pagos admin, fichas). |
| BFLA | ✅ medido hoy (cliente → `/usuarios` = 403) | Ídem: cubrir los roles nuevos OPERADOR / FINANZAS / AUDITOR. |
| JWT inválidos | ✅ token falso → 401 | Agregar: expirado, firma alterada, `alg: none`, refresh usado como access. |
| Inyecciones | ⚠️ | SQLi en filtros/búsqueda (buscador de fichas), XSS almacenado en tickets/chat, inyección en CSV exportado (`=CMD`), XXE en SOAP. |
| 429 ante fuerza bruta | ✅ existe | Hacer que el 429 sea Problem Details. |
| ZAP sin alertas High | sin medir | Correr ZAP baseline/full contra `http://localhost` y guardar el reporte. |
| SEC-08 y SEC-10 | ⚠️ "cumple parcial" desde el 19/10 | Cerrarlos o registrarlos como defectos con workaround. |

---

## 5. Defectos

Regla de la final: **0 Bloqueantes, 0 Críticos, ≤ 3 Mayores** con workaround documentado.
Hoy no existe registro de defectos. Detectados en este relevamiento (cargar en Jira):

| # | Severidad sugerida | Defecto |
|---|---|---|
| D-01 | **Crítico** | Con el broker caído, crear un ticket devuelve 500 a los 30 s y se pierde el ticket. |
| D-02 | Mayor | Tres formatos de error distintos en la API (no es Problem Details). |
| D-03 | Mayor | Timeout de Mercado Pago de 15 s (la consigna pide 5 s con fallback). |
| D-04 | Mayor | ActiveMQ sin volumen: un `docker compose down` borra mensajes pendientes. |
| D-05 | Menor | `SecurityConfig` deja público `/api/ping`, pero el endpoint está en `/ping` → `/api/ping` da 404. |
| D-06 | Menor | `contextLoads` falla si PostgreSQL no está levantado. |
| D-07 | Menor | 4 warnings de lint en el front (refs y `Date.now` durante el render). |
| D-08 | Menor | Tópico `viaje.eventos` configurado y sin uso. |

---

## 6. Documentación

| Documento | Estado |
|---|---|
| Manual de usuario (`MANUAL-USUARIO.md` / `.docx`) | ✅ existe — actualizar con reportes, cupones, pagos admin, auditoría, roles nuevos |
| **Plan de pruebas** | ❌ falta — alcance, niveles (unitario, integración, e2e, carga, seguridad, IA, accesibilidad), herramientas, criterios de entrada/salida, umbrales |
| **Matriz de trazabilidad** | ❌ falta — requisito (F-01…, SEC-…) → caso de prueba → resultado → defecto |
| **Registro de defectos** | ❌ falta — en Jira, con severidad, estado y workaround (ver §5) |
| Informe final de testing | ❌ falta — con los números reales |
| Declaración de uso de IA | ❌ falta |
| README | ⚠️ — un solo comando de build, requisitos, usuarios de demo, cómo correr tests/CI |
| Documentación de la API | ⚠️ — sumar OpenAPI (`springdoc-openapi`) ayuda en la defensa y en la prueba de Problem Details/ETag |

---

## 7. Orden sugerido hasta el 07/12

| Día | Tareas |
|---|---|
| **30/11** (checkpoint) | PR `panel-admin-completo` → `main`. Asignar QA en Jira. Mostrar este documento como plan. |
| 01/12 | CI con JaCoCo + build del front + gitleaks. Problem Details en toda la API. Timeout 5 s de MP. |
| 02/12 | Outbox + volumen de ActiveMQ + DLQ + consumidor idempotente (cierra D-01, D-04). Idempotency-Key y ETag. |
| 03/12 | Integración SOAP con WSDL (con Fault y XXE) + tópico `viaje.eventos` con 2 suscriptores + gateway de IA con su funcionalidad. Justificar stateful/stateless por escrito. |
| 04/12 | Tests hasta 80/70 de cobertura. PIT ≥ 60 %. Sonar en verde. |
| 05/12 | k6 (p95), ZAP, Lighthouse, re-correr seguridad. Cargar defectos y workarounds. |
| 06/12 | Plan de pruebas, matriz, informe, declaración de IA, manual. Ensayo de demo desde clon limpio. |
| **07/12** | Antes del turno: CI verde en `main`, `git tag v1.0-final` pusheado. |

**Defensa individual:** los dos integrantes tienen que poder explicar cualquier parte
(SOAP, outbox, idempotencia, gateway de IA, tests). Repartir la implementación, pero
revisar juntos cada PR.
