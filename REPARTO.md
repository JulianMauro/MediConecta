# Reparto del trabajo en dos partes

Los números son los de la tabla de status de [FALTANTES-ENTREGA-FINAL.md](FALTANTES-ENTREGA-FINAL.md).

- **Parte A — Integración** (branch `final-integracion`): construye lo que le falta al sistema.
- **Parte B — Calidad** (branch `final-calidad`): prueba y mide el sistema, y arma los documentos del QA. Instrucciones paso a paso: [PARTE-B.md](PARTE-B.md).

Los dos branches salen de `panel-admin-completo`. Ninguna parte necesita que la otra termine para avanzar.

---

## Parte A — Integración

| # | Punto |
|---|---|
| 15 | Errores en Problem Details, y el front leyendo `detail` |
| 16 | Outbox: no perder mensajes con el broker caído (**defecto crítico, va primero**) |
| 17 | DLQ con reintentos y reproceso |
| 18 | Consumidores idempotentes |
| 19 | Tópico `viaje.eventos` con 2 suscriptores |
| 20 | SOAP con WSDL, mock en el compose, Faults y XXE |
| 21 | Gateway de IA y su funcionalidad |
| 22 | Validar el emisor del JWT |
| 26 | Tests de resiliencia |
| 28 | Tests de la IA |
| 33 | `Idempotency-Key` |
| 34 | `ETag` / `If-Match` |
| 36 | Testcontainers |
| 24 y 25 (mitad) | Cobertura y mutation de **sus** módulos (el más flojo es `pago`) |
| 49 | Justificación stateful / stateless |
| 50 | Manual de usuario |
| 51 | Documentación final |

## Parte B — Calidad

| # | Punto |
|---|---|
| 13 | Pipeline de CI (**va primero**) |
| 11 | gitleaks sobre el historial |
| 14 | SonarCloud |
| 12 | README con el único comando |
| 24 y 25 (mitad) | Cobertura y mutation de **sus** módulos (los más flojos son `admin`, `operacion`, `membresia` y `cupon`) |
| 23 | Transiciones inválidas → 409, sobre la bicicleta |
| 27 | 5 escenarios E2E |
| 35 y 37 | Colección Postman y pruebas de contrato |
| 29, 30, 31, 32 | Carga, ZAP, dependencias y pruebas de seguridad |
| 6 y 38 | Los 11 warnings de lint, Lighthouse y responsive |
| 39 | Suite 3 veces sin tests inestables |
| 40 a 46 | Historias de usuario, plan, matriz, casos, informes y registro de defectos |
| 47 y 48 | Declaración de IA (cada uno le pasa lo suyo) y lecciones aprendidas |

---

## Qué carpetas toca cada uno

**Regla: si el archivo no es tuyo, no lo edites. Pedíselo al otro.**

| | Parte A | Parte B |
|---|---|---|
| Módulos del backend, código **y** tests (`modulos/…`) | `tickets`, `chatP2P`, `viaje`, `pago`, `estacion`, `notificacion`, `strike`, `saludo`, y los nuevos (SOAP, IA) | `admin`, `operacion`, `cupon`, `reportes`, `mantenimiento`, `logistica`, `flota`, `almacen`, `migracion`, `soporte`, `membresia`, `usuario`, `auth`, `auditoria`, `monitoreo` |
| Resto del backend | `seguridad/` (la de Java), `mensajeria/`, `persistencia/`, `web/` | — |
| Configuración | `pom.xml`, `docker-compose*.yml`, `application*.properties`, `.env.example`, `docker/` | `.github/`, `.gitleaks.toml`, `sonar-project.properties` |
| Front | `src/api/client.ts`, `TicketsPage.tsx`, `EstacionesSection.tsx` | Todo el resto de `frontend/` |
| Carpetas nuevas | `docs/arquitectura/` | `e2e/`, `postman/`, `carga/`, `docs/testing/` |
| Documentos | `MANUAL-USUARIO.md`, `DOCUMENTACION.md`, `COMPONENTES.md`, `MODULOS.md` | `README.md`, `seguridad/` (la de la raíz) |

### Cuatro cuidados para que el merge salga limpio

1. **A no cambia métodos públicos que ya existen** en sus services y entidades (ni nombre, ni parámetros, ni constructor de entidades). Solo agrega. `admin`, `soporte` y `membresia` los usan, y los tests de B se romperían sin que git avise.
2. **Nadie edita `src/test/.../testutil/Datos.java`**: lo usan los tests de los dos. Si falta un dato de prueba, va en un archivo nuevo (`DatosIntegracion.java` o `DatosCalidad.java`).
3. **B no toca el `pom.xml`.** El mínimo de cobertura se sube al final, ya con todo junto.
4. **Nadie edita `FALTANTES-ENTREGA-FINAL.md` en su branch.** El estado se marca en Jira y la tabla se actualiza al juntar.

En los tests de Postman, B controla el **código** de estado (404, 409) y no el texto del error: A le está cambiando el formato.

---

## Empezar

Parte A:

```
git fetch
git switch -c final-integracion origin/panel-admin-completo
git push -u origin final-integracion
```

Parte B:

```
git fetch
git switch -c final-calidad origin/panel-admin-completo
git push -u origin final-calidad
```

Cada uno commitea con **su** usuario de Git: la consigna pide participación visible de todos.

## Juntar (domingo 06/12 al mediodía)

1. PR de `final-calidad` a `panel-admin-completo`, y merge.
2. PR de `final-integracion` a `panel-admin-completo`, y merge.
3. Con todo junto: correr los tests, `docker compose up --build`, y repetir carga, ZAP y cobertura. Esos son los números que van en los informes.
4. PR de `panel-admin-completo` a `main`.

## Lo que hacen juntos

| # | Punto | Cuándo |
|---|---|---|
| 59 | Confirmar fecha y nombre del tag | Ya |
| 52 | QA designado y Jira al día | Desde hoy |
| 53 | Merge a `main` | Domingo |
| 54 | Build desde un clon limpio en otra PC | Domingo |
| 44 | Cerrar el informe con los números finales | Domingo |
| 58 | Ensayar la demo y explicarse cada uno su parte | Domingo |
| 56 y 57 | Tag en `main` y PDF en Teams | Lunes, antes de las 13:30 |
