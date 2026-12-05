# Parte B — Calidad: instrucciones

Guía para quien hace la Parte B y para la IA que lo ayude (Claude Code u otra). La Parte A
(integración: broker, SOAP, IA) la hace la otra persona del equipo, al mismo tiempo, en otro branch.

**Objetivo:** probar y medir PeopleBikes, y armar los documentos del QA para la entrega final
(lunes 07/12, antes de las 13:30; falta confirmar la fecha por Teams).

Leer antes de empezar:

1. [REPARTO.md](REPARTO.md): qué carpetas son de cada uno y cómo se junta todo.
2. [FALTANTES-ENTREGA-FINAL.md](FALTANTES-ENTREGA-FINAL.md): lo que pide la cátedra y qué falta.
3. `Criterios_Testing_TPO_Clase15.pdf`: el documento oficial. No está en el repo, pedírselo al equipo.

---

## 1. Preparar la PC

Hace falta Git, Docker Desktop, Java 17 y Node 22.

```
git clone https://github.com/JulianMauro/MediConecta.git
cd MediConecta
git switch -c final-calidad origin/final-integracion
git push -u origin final-calidad
docker compose up -d --build
```

- La app queda en `http://localhost`. Admin de desarrollo: `admin@mediconecta.com` / `admin1234`.
- Tests del backend, sin Docker: `./mvnw verify` (en Windows, `.\mvnw.cmd verify`). Tienen que pasar todos (292, con 1 salteado que necesita una clave de IA).
- Los commits van con **tu** usuario de Git. Revisarlo con `git config user.name` y `git config user.email`.

## 2. Reglas

1. **Tocar solo las carpetas de la Parte B.** Están en la tabla de `REPARTO.md`. Si hace falta cambiar algo de la Parte A, se anota y se le pide a la otra persona.
2. **No editar** `pom.xml`, `docker-compose.yml`, `testutil/Datos.java` ni `FALTANTES-ENTREGA-FINAL.md`.
3. **No inventar resultados.** Todo número de un informe sale de algo que se corrió, con su evidencia guardada. Ocultar un defecto crítico conocido invalida la entrega (condición G9).
4. **Si un test descubre un bug:** en un módulo de la Parte B, se arregla; en uno de la Parte A, se registra como defecto y se avisa. No se cambia el test para que pase.
5. **Tests de verdad.** La cátedra anula los que no verifican nada, y va a romper código en vivo esperando que alguno falle.
6. **No mergear a `main`, no crear el tag y no usar `push --force`.** Eso se hace en equipo el domingo.
7. Un commit por punto, con un mensaje claro, y push seguido.

**Para la IA:** al terminar cada punto, explicarle a la persona en pocas líneas qué se hizo, por qué y
qué le pueden preguntar, y agregarlo a `docs/testing/para-la-defensa.md`. No saber explicar algo
que está en la entrega cuenta como no hecho. Preguntar antes de crear cuentas, publicar algo o borrar datos.

---

## 3. Tareas, en orden

Los números son los de la tabla de status. 🔴 = sin esto se desaprueba.

### Primero: lo eliminatorio

**🔴 CI en GitHub Actions (13).** Archivo `.github/workflows/ci.yml`, que corra en cada push, en los PR y en los tags.
- Backend: `bash ./mvnw -B verify` con Java 17. **Usar `bash` adelante:** `mvnw` no tiene permiso de ejecución en Git.
- Front: `npm ci`, `npm run lint` y `npm run build` en `frontend/`, con Node 22.
- Subir `target/site/jacoco/` como artefacto, y correr gitleaks con el historial completo (`fetch-depth: 0`).
- *Listo cuando:* está en verde y tarda menos de 15 minutos. Ahí conviene un PR solo con el CI a `final-integracion`, así la Parte A también lo usa.

**🔴 gitleaks (11).** Escanear todo el historial.
- Puede marcar las claves de desarrollo que vienen por defecto (`JWT_SECRET`, `admin1234`). Esas se justifican en `.gitleaks.toml`.
- Si aparece un secreto **real**, parar y avisar al equipo: hay que cambiar esa clave.

**🔴 Análisis estático (14).** SonarCloud sobre el repo.
- La cuenta la crea una persona, y el token se carga como *secret* del repo. Solo puede hacerlo quien administra el repo (`JulianMauro`).
- Pide: Quality Gate aprobado, 0 bugs graves, 0 vulnerabilidades y duplicación de 3 % o menos.

**🔴 README (12).** El docente clona y levanta todo siguiendo **solo** el README, en 15 minutos o menos.
- Un único comando: `docker compose up --build`. Probarlo en una carpeta nueva y **sin** archivo `.env`.

**🔴 Documentos del QA (41, 42, 44, 45).** Plan de pruebas, matriz de trazabilidad, informe de ejecución y registro de defectos, en `docs/testing/`.
- Los defectos ya detectados están en la sección 9 de `FALTANTES-ENTREGA-FINAL.md`.
- Las historias de usuario son las que se comprometieron en la entrega del diseño (03/11). Sacarlas de Jira, no inventarlas. `ALCANCE.md` sirve de apoyo.
- El informe de ejecución se cierra el domingo, con los números de todo junto.

**🔴 Declaración de uso de IA (47).** Por cada herramienta: nombre y versión, para qué se usó, un prompt de ejemplo, qué se aceptó, qué se corrigió o descartó y cómo se verificó. Cada integrante aporta lo suyo.

### Después: para sacar al menos 4 en cada eje

**Cobertura y mutation (24, 25).** Metas del sistema: 80 % de líneas, 70 % de ramas y 60 % de mutation. Hoy: 67,1 % y 55,7 %. Los módulos de la Parte A ya cumplen: lo que falta es de los de abajo.

| Módulo | Líneas sin cubrir | Ramas sin cubrir |
|---|---|---|
| `admin` | 265 | 108 |
| `operacion` | 127 | 66 |
| `membresia` | 78 | 27 |
| `cupon` | 73 | 58 |
| `reportes` | 63 | 80 |
| `mantenimiento` | 56 | 24 |
| `logistica` | 54 | 32 |
| `flota` | 40 | 16 |

- Empezar por arriba. Como modelo sirve `TicketServiceTest`.
- El reporte de cobertura queda en `target/site/jacoco/index.html`.
- Mutation, de a un módulo (la corrida completa falló una vez y no se sabe por qué):

```
./mvnw test-compile org.pitest:pitest-maven:mutationCoverage "-DtargetClasses=com.mediconecta.modulos.cupon.service.*" "-DtargetTests=com.mediconecta.modulos.cupon.*"
```

**Estados de la bicicleta (23).** Test parametrizado con todas las transiciones inválidas. Cada una tiene que dar 409.

**Historias y casos (40, 43).** Formato Dado / Cuando / Entonces, 3 criterios o más por historia y prioridad MoSCoW. Al menos 40 % de los casos, negativos o de borde.

**5 tests E2E (27).** Playwright, en `e2e/` con su propio `package.json`, y corriendo en el CI:
1. Registro e ingreso.
2. Contratar un plan y pagarlo en modo simulado.
3. Sacar y devolver una bici.
4. Abrir un ticket y que un admin lo tome.
5. Un admin crea una estación.

**Carga (29).** k6 en `carga/`: 50 usuarios, 5 minutos, 3 endpoints críticos. Meta: p95 menor a 500 ms y menos de 1 % de errores.

**Seguridad (30, 31, 32, 46).** Todo contra `localhost`, nunca contra un sitio ajeno.
- ZAP: 0 alertas High, y cada Medium justificada.
- Trivy o Dependency-Check: 0 CVE críticas o altas sin mitigar.
- Re-correr `seguridad/tests-seguridad.mjs`. **Antes hay que adaptarlo:** apunta a `https://localhost` y hoy la app local es `http`.

### Si queda tiempo

- **Postman y contrato (35, 37):** la OpenAPI está en `http://localhost/api/docs` (más de 130 operaciones). Todos los errores salen en formato Problem Details: el motivo está en `detail`.
- **Lint y accesibilidad (6, 38):** quedan 11 warnings. Lighthouse de 90 o más, y probar a 360, 768 y 1280 px.
- **Suite 3 veces seguidas (39)** con el mismo resultado.
- **Lecciones aprendidas (48):** 3 defectos que se detectaron tarde.

---

## 4. Lo que una IA no puede hacer

- Jira: designar el QA y cargar historias, casos y defectos con estado, responsable y vínculo.
- Crear la cuenta de SonarCloud.
- Subir los documentos a Teams, en un único PDF: `Clase15_Grupo3_PeopleBikes_Testing.pdf`.
- Estudiar para la defensa.

## 5. Al terminar

PR de `final-calidad` a `final-integracion`, el domingo 06/12 al mediodía. Los pasos para juntar están en `REPARTO.md`.
