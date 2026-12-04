# PeopleBikes — Qué falta para la entrega final

Relevamiento del 29/11/2026 sobre la rama `panel-admin-completo`. Fuentes:

1. **`Criterios_Testing_TPO_Clase15.pdf`** — criterios de testing (G1–G9, ejes A–E, entregables del QA).
2. Texto del 3er checkpoint / entrega final (umbrales actualizados, tag `v1.0-final`).
3. `TP_Integrador_DesarrolloAplicacionesII.docx` — checklist obligatorio de la Sección 6.

Lo marcado **medido** se probó hoy contra la app levantada con Docker. Lo marcado
**sin verificar** depende de algo fuera del repo (Jira, Teams).

> ⚠️ **Fechas y tag:** el PDF de criterios habla de la prueba del 10/11 con tag `v1.0-testing`;
> el texto más nuevo dice entrega final 07/12 con tag `v1.0-final`; la consigna general dice
> 30/11 y 21/12 en distintos lugares. Confirmar fecha y nombre del tag por Teams. El PDF aclara
> que los umbrales son **mínimos** y la cátedra puede subirlos.

> **Para aprobar:** cumplir **todas** las G1–G9 **y** sacar **≥ 4 en cada eje** (A 25 %, B 25 %,
> C 20 %, D 20 %, E 10 %). Un eje bajo 4 desaprueba aunque el promedio alcance. La nota puede ser
> individual: quien no pueda explicar un test de su autoría puede desaprobar solo.

---

## 0. Estado medido hoy

| Qué | Resultado |
|---|---|
| Copia limpia del último commit compila (backend + front) | ✅ (antes de `218042d` **no compilaba**: faltaban los archivos de `reportes`) |
| `docker compose up -d --build` levanta postgres, activemq, backend, frontend, pgadmin | ✅ todos *healthy* |
| Login, registro, estaciones, bicis, planes, usuarios, reportes, tickets, sistema | ✅ |
| Ticket → cola `tickets.nuevos` → listener lo procesa | ✅ |
| Sin token / token falso / `alg=none` / refresh usado como access → 401 | ✅ |
| Cliente pidiendo `/usuarios` (BFLA) → 403 | ✅ |
| Mass assignment: registro con `"rol":"ADMIN","activo":false` | ✅ se ignora: queda CLIENTE y activo |
| Fuerza bruta: 6.º intento → 429, aun cambiando `X-Forwarded-For` | ✅ (nginx pisa el header) |
| XSS en motivo de ticket | ⚠️ se guarda crudo; React lo escapa al mostrar (no hay `dangerouslySetInnerHTML`). Revisar el CSV exportado y el chat. |
| Headers de la API (CSP, X-Content-Type-Options, X-Frame-Options) | ✅ |
| Headers del **front** en `http://localhost` | ❌ ninguno de seguridad (CSP, X-Content-Type-Options): ZAP lo va a marcar |
| **Broker apagado → crear ticket** | ❌ **500 a los 30 s y el ticket se pierde** |
| Formato de error | ❌ 3 formatos distintos, ninguno Problem Details |
| `mvnw test` | ⚠️ 172 tests, 1 error: `contextLoads` necesita PostgreSQL |
| Cobertura capa de negocio (`*.service*`) | ❌ **56,9 % líneas / 42,5 % ramas** (meta 80 / 70) |
| `npm run lint` | ⚠️ 4 warnings |

Datos que dejó el smoke test: cuentas `qa…@test.com` / `mass…@test.com` (ids 64–66) y tickets 41, 43, 44.
Marcarlas como cuenta de prueba desde el panel de Usuarios.

---

## 1. Condiciones de admisibilidad G1–G9 [ELIMINATORIO]

Se verifican en los primeros 5 minutos. **Falla una → desaprobado y a recuperatorio.**

| # | Condición (PDF) | Estado | Qué falta |
|---|---|---|---|
| **G1** | Clonar en máquina limpia y levantar **todo** (app, base, broker, **mocks SOAP/REST**) con un único comando documentado, en ≤ 15 min, siguiendo solo el README | ⚠️ | `docker compose up --build` anda, pero: (a) faltan los **mocks SOAP y REST** en el compose (hoy no hay SOAP y Mercado Pago es externo); (b) probarlo desde un clon limpio **sin `.env`** en otra PC y cronometrarlo; (c) el README tiene que decir exactamente ese comando y nada más. |
| **G2** | Tag creado en `main` antes de la hora límite; lo posterior no cuenta | ❌ | `main` está ~33 commits atrás. PR `panel-admin-completo` → `main` y después `git tag v1.0-final && git push origin v1.0-final` **antes de las 13:30**. |
| **G3** | CI que compila, corre **todas** las pruebas **y el análisis estático**, en verde sobre el tag | ❌ | No existe `.github/workflows/`. Ver §3. |
| **G4** | Plan de pruebas, matriz de trazabilidad, informe de ejecución y registro de defectos **subidos a Teams** antes de las 13:30 | ❌ | Ninguno existe. Ver §2. |
| **G5** | Jira: cada caso de prueba y cada defecto con estado real, responsable y vínculo a la HU; QA cargado con ese rol | sin verificar | Cargar casos y defectos en Jira, linkeados a las HU, y darle acceso de lectura al docente. |
| **G6** | Sin secretos en **ningún commit** (gitleaks / trufflehog en vivo) | ✅ preliminar | Búsqueda por patrones sin hallazgos. Correr **gitleaks** y **trufflehog** sobre todo el historial y dejar gitleaks en el CI. Los defaults de desarrollo (`JWT_SECRET` en `application.properties` y `docker-compose.yml`, `admin1234`) pueden saltar como hallazgo: sacarlos o justificarlos con `.gitleaksignore` explicado en el informe. |
| **G7** | Demo en vivo del flujo principal de punta a punta | ⚠️ | El flujo anda. Falta guion: registro → contratar plan → pagar → sacar bici → devolver → ticket. Ensayarlo con datos cargados y con Mercado Pago en modo simulado. |
| **G8** | Declaración de uso de IA completa (sección 8 del PDF) | ❌ | Ver §6 Eje E. |
| **G9** | Honestidad: ningún defecto conocido omitido. **Un bloqueante o crítico conocido y no reportado invalida la entrega** | ❌ | Registrar **todos** los defectos de §7, incluido D-01 (crítico). Si no se arregla, igual tiene que estar reportado. |

---

## 2. Entregables del QA (un único PDF + enlaces)

Nombre: **`Clase15_Grupo3_PeopleBikes_Testing.pdf`** (confirmar si cambia para la final), más
enlaces a repo, run del CI, Jira, SonarCloud, colección Postman y reportes.

| # | Entregable | Estado | Contenido mínimo |
|---|---|---|---|
| 1 | Plan y estrategia de pruebas | ❌ | Alcance y fuera de alcance; niveles (unitario, integración, contrato, E2E, no funcional); entornos; datos de prueba; criterios de entrada y salida; **matriz de riesgos probabilidad × impacto** y qué prueba cubre cada riesgo. |
| 2 | Matriz de trazabilidad | ❌ | HU → criterio → caso(s) → test automatizado (ruta/clase) → resultado → evidencia → defecto. **Sin huecos.** |
| 3 | Especificación de casos | ❌ | Id, precondición, datos, pasos, esperado, prioridad, tipo, automatizado sí/no. **≥ 40 % negativos o de borde.** |
| 4 | Informe de ejecución | ❌ | Totales por nivel, cobertura, mutation score, tiempos, performance, captura del Quality Gate. |
| 5 | Registro de defectos | ❌ | Id Jira, severidad y prioridad, pasos, esperado vs. obtenido, evidencia, estado, causa raíz de los cerrados. |
| 6 | Informe de seguridad | ⚠️ | Hay matriz SEC-01..10 de la Clase 11 (`seguridad/`). Falta: re-correrla, sumar ZAP, SCA (dependencias) y escaneo de secretos. SEC-08 y SEC-10 siguen "cumple parcial". |
| 7 | Declaración y plan de IA | ❌ | Ver §6 Eje E. |
| 8 | Lecciones aprendidas | ❌ | 3 defectos que llegaron tarde, por qué no se vieron y qué prueba los hubiera atrapado. Candidatos reales: el commit que no compilaba (G1/CI), el broker caído que pierde tickets (prueba de resiliencia), los formatos de error distintos (prueba de contrato). |

---

## 3. CI (G3) y Eje B — Código y pruebas automatizadas

Pipeline a crear en `.github/workflows/ci.yml`, **≤ 15 min** en total:

1. `./mvnw verify` con tests unitarios + integración.
2. **JaCoCo** con `check` (líneas ≥ 80 %, ramas ≥ 70 % sobre los paquetes de negocio).
3. **PIT** sobre el dominio con `mutationThreshold=60`.
4. **SonarCloud** con Quality Gate (token como *secret* del repo).
5. **Newman** corriendo la colección Postman contra la app levantada en el job.
6. **E2E** (≥ 5 escenarios, Playwright recomendado porque el front es React).
7. Front: `npm ci && npm run lint && npm run build`.
8. **gitleaks** y **Dependency-Check o Trivy**.

| Criterio (PDF) | Umbral | Hoy | Qué falta |
|---|---|---|---|
| Cobertura líneas, negocio | ≥ 80 % | **56,9 %** | Tests de `operacion`, `mantenimiento`, `logistica`, `estacion`, `flota`, `cupon`, `admin`, `reportes`. |
| Cobertura ramas, negocio | ≥ 70 % | **42,5 %** | Casos de error y borde. |
| Mutation score (dominio) | ≥ 60 % | sin medir | Configurar PIT. Además el docente **cambia código en vivo** (invierte una condición, cambia un límite, borra una validación) y espera que algún test falle. |
| Quality Gate Sonar | Aprobado; 0 bugs Blocker/Critical; 0 vulnerabilidades; duplicación ≤ 3 %; ratings A; 100 % hotspots revisados | sin medir | Configurar SonarCloud y limpiar. |
| Integración con dependencias reales | Base y broker reales en contenedor, no mocks en memoria | ❌ | **Testcontainers** (PostgreSQL + ActiveMQ) para repositorios y consumidores. Arregla también `contextLoads`. |
| Pruebas de API | Colección versionada, en CI, **todos los endpoints** con 1 éxito y 1 error | ❌ | Colección Postman en el repo + Newman. Hay ~150 endpoints: priorizar y generar con ayuda de la OpenAPI. |
| Pruebas de contrato | Respuestas validadas contra **OpenAPI y WSDL publicados** | ❌ | Publicar OpenAPI (`springdoc-openapi`), el WSDL del SOAP, y correr **Schemathesis** (OpenAPI) y SoapUI o test propio (WSDL). |
| Entidad central (patrón State) | **Toda** transición inválida probada y devuelve **409** | ⚠️ | Hay muchos 409 en los services. Declarar la entidad central (Viaje o Bicicleta) y hacer un JUnit 5 parametrizado con **todas** las transiciones inválidas. |
| Tiempo del pipeline | ≤ 15 min | — | Cachear Maven y npm. |
| Flaky | 0: suite 3 veces seguidas, mismo resultado | sin medir | Correrla 3 veces en CI y guardar evidencia. |

**Tests que se anulan:** sin aserciones o triviales, que mockean la propia clase bajo prueba,
`@Disabled` sin justificar, o que pasan aunque se borre el código. Revisar los 172 actuales.

---

## 4. Eje A — Historias de usuario y criterios de aceptación

| Requisito (PDF) | Estado | Qué falta |
|---|---|---|
| HU en **Gherkin** (Dado / Cuando / Entonces), medibles | ❌ | No hay HU en el repo (`ALCANCE.md` tiene funciones F-01…). Convertir las comprometidas el 03/11. |
| ≥ 3 criterios por HU (feliz, alternativo, error) + 1 ante falla del externo si integra | ❌ | Las de pago (MP), estaciones (Geocoding), tickets (broker) y SOAP suman el criterio de falla externa. |
| Prioridad **MoSCoW**; ningún criterio de una "Must" puede fallar | ❌ | Asignar prioridad. |
| 100 % HU ejecutadas, ≥ 95 % criterios pasados | ❌ | Ejecutar y registrar. |
| **≥ 5 escenarios E2E** en el pipeline | ❌ | Playwright: login, contratar plan + pagar simulado, sacar y devolver bici, ticket + chat, admin crea estación. |
| Prueba del manual: el docente hace una tarea al azar solo con el manual | ⚠️ | `MANUAL-USUARIO.md` existe; falta lo nuevo del panel (reportes, cupones, pagos admin, auditoría, roles). Que alguien que no lo escribió lo pruebe. |
| Exploratoria (10 min): datos inválidos, doble clic, volver atrás, **sesión expirada**, recarga a mitad, **concurrencia entre 2 usuarios** | sin verificar | Probarlo antes: doble clic en "Pagar" y "Sacar bici", dos usuarios tomando la misma bici o el mismo ticket. |
| Responsive a **360, 768 y 1280 px**; **Lighthouse/axe ≥ 90**, sin violaciones críticas WCAG 2.2 AA | sin medir | Correr Lighthouse en login, home, mapa, cuenta, panel. Ojo con el contraste del fondo de rayas. |

---

## 5. Eje C — Integración y resiliencia

| Escenario (PDF) | Estado | Qué falta |
|---|---|---|
| **SOAP**: respuesta válida, Fault de negocio, Fault técnico; el Fault no llega crudo al usuario | ❌ **no existe** | Cliente SOAP + **mock SOAP en el compose** con su WSDL, que pueda devolver los 3 casos. Ya era obligatorio en el 2.º parcial. |
| Externo SOAP o REST no responde en **5 s** | ⚠️ | Mercado Pago espera **15 s**. Bajar a 5 s, reintento acotado o circuit breaker (Resilience4j), fallback comunicado al usuario. Test con WireMock que tarde 6 s. Geocoding ya tiene 5 s con fallback. |
| **Broker apagado y vuelto a levantar**: no se pierden mensajes, se recupera solo, sin estado inconsistente | ❌ **medido** | Hoy: 500 a los 30 s y el ticket se pierde. **Transactional Outbox** + volumen para los datos de ActiveMQ + timeout de conexión corto. |
| Mensaje duplicado → se procesa una vez | ❌ | Tabla de mensajes procesados con PK única en los consumidores. |
| Mensaje inválido o que falla N veces → **DLQ** con registro y reproceso | ❌ | `RedeliveryPolicy` + DLQ por cola + forma de reprocesar (endpoint admin o consola). |
| Falla a mitad de transacción → rollback; outbox o compensación documentada | ⚠️ | `@Transactional` existe. Documentar y testear el flujo contratar → pagar → activar con falla en el medio. |
| POST repetido con misma **Idempotency-Key** → un único recurso, misma respuesta | ❌ | Filtro/servicio con tabla de claves en los POST críticos. |
| PUT con **ETag** viejo → **412** | ❌ | `@Version` + `ETag` / `If-Match`. |
| Errores en **Problem Details (RFC 9457)** y códigos correctos (400/401/403/404/409/422/429/5xx) | ❌ | Hoy: `{status,message}`, `{timestamp,status,error,path}` y `{error}` (429). Unificar con `ProblemDetail`, incluido seguridad y rate limit. Actualizar `frontend/src/api/client.ts` para leer `detail`. |
| **Carga: 50 usuarios, 5 min, 3 endpoints críticos → p95 < 500 ms y error < 1 %** | sin medir | k6 sobre login, listado de estaciones y sacar/devolver bici. Adjuntar reporte. Poner `spring.jpa.show-sql=false` también fuera de Docker. |

Del checklist de la consigna (Sección 6) también falta el **tópico pub/sub**: `viaje.eventos`
está configurado pero nadie publica ni se suscribe. Publicar "viaje finalizado" con ≥ 2 suscriptores.

---

## 6. Eje D — Seguridad (lo que la cátedra ejecuta en vivo)

| Prueba (PDF) | Estado | Qué falta |
|---|---|---|
| BOLA / IDOR (A pide recurso de B) → 403/404 | ✅ SEC de la Clase 11 | Re-correr `seguridad/tests-seguridad.mjs` sumando endpoints nuevos (reportes, cupones, pagos admin, fichas). |
| BFLA → 403 | ✅ medido | Cubrir roles OPERADOR / FINANZAS / AUDITOR. |
| JWT vencido, firma alterada, `alg=none`, otro emisor → 401 | ⚠️ `alg=none` y falso medidos | Agregar tests de vencido, firma alterada y otro emisor (validar `iss`). |
| Mass assignment → ignorado o 400 | ✅ medido en registro | Probar también en PUT de usuario, plan (precio) y pago (estado). |
| SQLi / NoSQL / XSS en todos los campos de texto | ⚠️ | XSS se escapa en React; revisar CSV (inyección de fórmulas `=`, `+`, `-`, `@`) y buscador de fichas. |
| **XXE** en el canal SOAP | ❌ | Parser con DTD deshabilitado + test con payload XXE. |
| Fuerza bruta → 429 | ✅ medido | Que el 429 salga como Problem Details. |
| **ZAP** baseline + activo autenticado → 0 High, Medium justificadas una por una | sin medir | Correr y adjuntar. Primero agregar headers de seguridad al nginx del front (hoy no tiene CSP ni `X-Content-Type-Options`). |
| Dependencias (Dependency-Check / Trivy / Snyk) → 0 CVE críticas/altas sin mitigar | sin medir | Sumar al CI, para Maven, npm y las imágenes Docker. |
| Headers, CORS, cookies | ⚠️ | API ✅; front ❌; CORS sin `*` ✅ (falla al arrancar si se configura). No hay cookies de sesión. |
| Logs y errores sin stack traces ni datos personales ni tokens | ⚠️ | SEC-10 quedó parcial. Revisar logs de login, pagos y migración. |
| TLS y hash adaptativo | ⚠️ | BCrypt ✅. TLS: solo con el contenedor `red` / Caddy en prod; documentarlo. |

---

## 7. Eje E — Inteligencia artificial

**8.1 IA usada para testear (obligatorio, es G8):** por cada herramienta (por ejemplo Claude
Code, Copilot): nombre y versión, para qué se usó, un prompt representativo, qué salida se
aceptó, qué se corrigió o descartó y cómo se verificó.
- Todo test generado con IA tiene que estar **revisado y commiteado por un integrante** que lo
  pueda explicar. Hoy hay 5 commits con autor Claude: el informe tiene que reflejarlo.
- Un "CUMPLE" dictaminado por IA sin test ni evidencia cuenta como **NO VERIFICABLE**.
- Suma mostrar **un caso donde la IA se equivocó** y cómo lo detectaron. Candidato real: el
  primer diagnóstico de este relevamiento dijo "no compila" sin aclarar que era solo lo commiteado.

**8.2 IA por usar (plan):** qué herramientas suman, con objetivo medible y riesgo que controlan.

**8.3 Funcionalidad de IA en el sistema:** el PDF la pide "si el sistema la incorpora", pero el
texto del checkpoint pide **la funcionalidad de IA funcionando a través de su gateway**, así que
hay que tenerla. Hoy **no existe**. Además de construirla, testear:
- casos propios con salida esperada y criterio de evaluación;
- inyección de prompt directa e indirecta (no ejecuta instrucciones ajenas ni revela el prompt);
- pedidos fuera de dominio o peligrosos → respuesta acotada;
- no expone datos de otro usuario;
- proveedor caído o lento → fallback sin romper el flujo (OWASP Top 10 para LLM).

Idea acotada: asistente en tickets que sugiere categoría y una respuesta borrador al admin,
detrás de un `GatewayIA` con timeout, filtro de datos personales y fallback "sin sugerencia".

---

## 8. Checklist de la consigna general (Sección 6 del TP Integrador)

| Requisito | Estado |
|---|---|
| ≥ 6 componentes con interfaz documentada | ✅ |
| 1 stateful y 1 stateless **justificados por escrito** | ❌ falta el texto (candidatos: viaje en curso / rate limit en memoria vs. services REST con JWT) |
| Capas en cada componente | ✅ |
| ≥ 3 patrones justificados | ✅ `patrones.md` |
| **SOAP con WSDL** | ❌ |
| REST con partner moderno | ✅ Mercado Pago |
| Cola punto a punto | ✅ `tickets.nuevos` |
| **Tópico pub/sub** | ❌ |
| Seguridad por rol en ≥ 2 operaciones | ✅ |
| Transacciones declarativas | ✅ |
| Git incremental con **participación visible de todos** | ⚠️ AgusPuli 27, Claude 5, Julián Mauro 2 |
| Documentación final consolidada (10–15 páginas, PDF) | ⚠️ |

---

## 9. Registro de defectos detectados

Criterio de salida: **0 Bloqueantes, 0 Críticos, ≤ 3 Mayores** con workaround documentado.
Un crítico que encuentra la cátedra y el equipo no reportó descuenta más que uno reportado.

| # | Severidad (según PDF) | Defecto | Workaround si no se llega |
|---|---|---|---|
| D-01 | **Crítica** (pérdida de datos) | Con el broker caído, crear un ticket da 500 a los 30 s y el ticket se pierde. | — (tiene que estar resuelto) |
| D-02 | Mayor | Errores en 3 formatos distintos, no Problem Details. | El front muestra el `message` |
| D-03 | Mayor | Timeout de Mercado Pago de 15 s (pedido: 5 s con fallback). | Pago queda pendiente; botón "reintentar" |
| D-04 | Mayor | ActiveMQ sin volumen: `docker compose down` borra mensajes pendientes. | Usar `stop` en vez de `down` |
| D-05 | Mayor | El front servido por nginx no manda headers de seguridad (CSP, `X-Content-Type-Options`). | — |
| D-06 | Menor | `/api/ping` está abierto en `SecurityConfig` pero el endpoint es `/ping` → 404. | Usar `/actuator/health` |
| D-07 | Menor | `contextLoads` falla sin PostgreSQL levantado. | Levantar la base antes |
| D-08 | Menor | 4 warnings de lint en el front. | — |
| D-09 | Menor | Tópico `viaje.eventos` configurado sin uso. | — |

Ya hay 4 Mayores: **hay que cerrar al menos uno** además del crítico.

---

## 10. Orden sugerido

| Día | Tareas |
|---|---|
| 30/11 (checkpoint) | Asignar QA en Jira. Mostrar este documento como plan y el ensayo de G1–G9. PR `panel-admin-completo` → `main`. |
| 01/12 | CI con JaCoCo, Sonar, gitleaks, build del front. Problem Details. Headers del front. Timeout 5 s de MP. |
| 02/12 | Outbox + volumen ActiveMQ + DLQ + consumidor idempotente. Idempotency-Key y ETag. Testcontainers. |
| 03/12 | SOAP con WSDL + mock en el compose (Fault y XXE). Tópico `viaje.eventos`. Gateway de IA. |
| 04/12 | Tests hasta 80/70 + PIT ≥ 60 %. State parametrizado. Colección Postman + Newman. OpenAPI + Schemathesis. |
| 05/12 | 5 E2E en Playwright. k6, ZAP, Dependency-Check, Lighthouse. Re-correr seguridad. |
| 06/12 | HU en Gherkin + matriz + casos + informe + defectos + declaración IA + lecciones. Manual actualizado. Ensayo desde clon limpio. |
| Día de la entrega | Antes de las 13:30: CI verde en `main`, tag pusheado, PDF del QA subido a Teams. |

**Defensa individual:** cualquier integrante responde sobre cualquier test, defecto o
herramienta. "No saber explicar algo que figura en la entrega cuenta como no hecho."

---

## 11. Tabla de status

Quién hace cada punto: ver [REPARTO.md](REPARTO.md).

Columna **Peso**: 🔴 bloquea la aprobación · 🟠 necesario para ≥ 4 en su eje · 🟢 suma puntos.
Columna **Esfuerzo**: S = menos de 30 min · M = 30 min a 2 h · L = más de 2 h.
Columna **Quién**: Claude = se puede hacer en sesión sin revisión de diseño · Equipo = depende de ustedes · Ambos = Claude lo hace y el equipo lo revisa y lo tiene que poder defender.
Estado: ⬜ pendiente · 🟨 en curso · ✅ hecho.

| # | Punto | Origen | Peso | Esfuerzo | Quién | Estado |
|---|---|---|---|---|---|---|
| 1 | Headers de seguridad en el nginx del front (CSP, `X-Content-Type-Options`, etc.) — hecho; falta verlo en el contenedor | D-05 / Eje D | 🟠 | S | Claude | 🟨 |
| 2 | Timeout de Mercado Pago a 5 s | D-03 / Eje C | 🟠 | S | Claude | ✅ |
| 3 | Volumen persistente para ActiveMQ — hecho; falta probarlo con Docker | D-04 / Eje C | 🟠 | S | Claude | 🟨 |
| 4 | `/api/ping` abierto pero mapeado en `/ping` | D-06 | 🟢 | S | Claude | ✅ |
| 5 | `contextLoads` sin depender de PostgreSQL | D-07 / G3 | 🔴 | S | Claude | ✅ |
| 6 | 4 warnings de lint del front — eran 15 en total: 4 resueltos, quedan 11 | D-08 | 🟢 | S | Claude | 🟨 |
| 7 | `spring.jpa.show-sql=false` en el perfil por defecto | Eje C (carga) | 🟢 | S | Claude | ✅ |
| 8 | JaCoCo en el `pom.xml` (reporte + `check` por paquete de negocio) | G3 / Eje B | 🔴 | S | Claude | ✅ |
| 9 | PIT en el `pom.xml` (medir mutation score) | Eje B | 🟠 | S | Claude | ✅ |
| 10 | OpenAPI publicada (`springdoc-openapi`) | Eje B (contrato) | 🟢 | S | Claude | ✅ |
| 11 | Config de gitleaks + escaneo del historial | G6 | 🔴 | S | Claude | ⬜ |
| 12 | README con el único comando de build | G1 | 🔴 | S | Claude | ⬜ |
| 13 | Pipeline de CI (GitHub Actions): tests, JaCoCo, build y lint del front, gitleaks | G3 | 🔴 | M | Claude | ⬜ |
| 14 | Análisis estático en el CI (SonarCloud) | G3 / Eje B | 🔴 | S | Equipo (cuenta + token) | ⬜ |
| 15 | Problem Details (RFC 9457) en toda la API + front leyendo `detail` | D-02 / Eje C | 🔴 | M | Ambos | ⬜ |
| 16 | Outbox: no perder mensajes con el broker caído | D-01 / G9 | 🔴 | M | Ambos | ⬜ |
| 17 | DLQ con reintentos y reproceso | Eje C | 🟠 | M | Ambos | ⬜ |
| 18 | Consumidores idempotentes | Eje C | 🟠 | M | Ambos | ⬜ |
| 19 | Tópico `viaje.eventos` con 2 suscriptores | Consigna §6 / D-09 | 🔴 | M | Ambos | ⬜ |
| 20 | SOAP con WSDL + mock en el compose + Faults + XXE | Consigna §6 / G1 / Eje C | 🔴 | L | Ambos | ⬜ |
| 21 | Gateway de IA y su funcionalidad | Checkpoint / Eje E | 🔴 | L | Ambos (+ API key del equipo) | ⬜ |
| 22 | Validar emisor del JWT + tests de vencido y firma alterada | Eje D | 🟠 | S | Claude | ⬜ |
| 23 | Test parametrizado de transiciones inválidas → 409 | Eje B | 🟠 | M | Ambos | ⬜ |
| 24 | Subir cobertura a 80 % líneas / 70 % ramas | Eje B | 🟠 | L | Ambos | ⬜ |
| 25 | Mutation score ≥ 60 % | Eje B | 🟠 | L | Ambos | ⬜ |
| 26 | Tests de resiliencia (broker caído, duplicado, DLQ, timeout) | Eje C | 🟠 | M | Ambos | ⬜ |
| 27 | 5 escenarios E2E (Playwright) en el CI | Eje A | 🟠 | M | Ambos | ⬜ |
| 28 | Tests de la funcionalidad de IA | Eje E | 🟠 | M | Ambos | ⬜ |
| 29 | Prueba de carga k6 (50 usuarios, 5 min, p95 < 500 ms) | Eje C | 🟠 | M | Claude | ⬜ |
| 30 | Escaneo ZAP (0 High) | Eje D | 🟠 | M | Claude | ⬜ |
| 31 | Escaneo de dependencias (Dependency-Check / Trivy) | Eje D | 🟠 | S | Claude | ⬜ |
| 32 | Re-correr pruebas de seguridad con endpoints nuevos | Eje D | 🟠 | M | Claude | ⬜ |
| 33 | `Idempotency-Key` en POST críticos | Eje C | 🟢 | M | Ambos | ⬜ |
| 34 | `ETag` / `If-Match` → 412 | Eje C | 🟢 | M | Ambos | ⬜ |
| 35 | Colección Postman + Newman en el CI | Eje B | 🟢 | L | Ambos | ⬜ |
| 36 | Testcontainers (PostgreSQL + ActiveMQ) | Eje B | 🟢 | M | Ambos | ⬜ |
| 37 | Pruebas de contrato (Schemathesis / WSDL) | Eje B | 🟢 | M | Claude | ⬜ |
| 38 | Lighthouse ≥ 90 + responsive 360/768/1280 | Eje A | 🟢 | M | Ambos | ⬜ |
| 39 | Correr la suite 3 veces (sin flaky) | Eje B | 🟢 | S | Claude | ⬜ |
| 40 | Historias de usuario en Gherkin con MoSCoW | Eje A | 🟠 | L | Ambos | ⬜ |
| 41 | Plan y estrategia de pruebas | G4 | 🔴 | M | Ambos | ⬜ |
| 42 | Matriz de trazabilidad | G4 | 🔴 | M | Ambos | ⬜ |
| 43 | Especificación de casos (≥ 40 % negativos/borde) | Eje A | 🟠 | M | Ambos | ⬜ |
| 44 | Informe de ejecución | G4 | 🔴 | M | Ambos | ⬜ |
| 45 | Registro de defectos | G4 / G9 | 🔴 | S | Ambos | ⬜ |
| 46 | Informe de seguridad | Eje D | 🟠 | M | Ambos | ⬜ |
| 47 | Declaración y plan de uso de IA | G8 / Eje E | 🔴 | M | Equipo | ⬜ |
| 48 | Lecciones aprendidas | Entregable 8 | 🟢 | S | Ambos | ⬜ |
| 49 | Justificación stateful / stateless | Consigna §6 | 🔴 | S | Ambos | ⬜ |
| 50 | Manual de usuario actualizado | Eje A | 🟠 | M | Ambos | ⬜ |
| 51 | Documentación final (10–15 páginas) | Consigna | 🟢 | L | Ambos | ⬜ |
| 52 | QA designado y Jira al día | G5 | 🔴 | M | Equipo | ⬜ |
| 53 | Merge `panel-admin-completo` → `main` | G2 | 🔴 | S | Equipo | ⬜ |
| 54 | Build desde clon limpio en otra PC (≤ 15 min) | G1 | 🔴 | S | Equipo | ⬜ |
| 55 | Commits de todos los integrantes | Consigna §6 | 🟠 | — | Equipo | ⬜ |
| 56 | Tag de release en `main` antes de las 13:30 | G2 | 🔴 | S | Equipo | ⬜ |
| 57 | PDF del QA subido a Teams | G4 | 🔴 | S | Equipo | ⬜ |
| 58 | Ensayo de la demo | G7 | 🔴 | M | Equipo | ⬜ |
| 59 | Confirmar fecha y nombre del tag por Teams | — | 🔴 | S | Equipo | ⬜ |
