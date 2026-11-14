// Arma el informe de la matriz de seguridad (HTML y PDF) a partir de la evidencia
// que deja tests-seguridad.mjs en seguridad/evidencias/. Los checks, los numeros y
// los veredictos salen de resultados.json: aca solo se escribe lo que no se mide
// (Dado/Cuando/Entonces, origen, referencias y responsables).
//
// Uso, despues de correr los tests:
//   node seguridad/generar-informe.mjs
//
// Deja seguridad/informe.html y Clase11_Grupo3_PeopleBikes_Seguridad.pdf en la raiz.
// El PDF lo imprime Edge (o Chrome) en modo headless.

import { existsSync, readFileSync, writeFileSync } from 'node:fs';
import { execFileSync } from 'node:child_process';
import { fileURLToPath, pathToFileURL } from 'node:url';

const aqui = (ruta) => new URL(ruta, import.meta.url);
const { inicio, resumen, resultados } = JSON.parse(readFileSync(aqui('./evidencias/resultados.json'), 'utf8'));
const transcript = readFileSync(aqui('./evidencias/resultados.txt'), 'utf8');
const junit = readFileSync(aqui('./evidencias/junit.txt'), 'utf8');

const esc = (s) => String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');
const fecha = new Date(inicio).toLocaleString('es-AR', {
	timeZone: 'America/Argentina/Buenos_Aires',
	dateStyle: 'long',
	timeStyle: 'short',
});

// ---- Lo que no se mide: definicion de cada criterio ------------------------------------

const CRITERIOS = [
	{
		id: 'SEC-01',
		tipo: 'Web/API',
		origen: 'Ya hecho',
		origenDetalle: 'Filtro JWT y respuesta 401 de SecurityConfig, desde el diseño original.',
		responsable: 'Agustín Pulido',
		dado: 'un endpoint privado de la API (/api/viajes, /api/auth/me, /api/usuarios)',
		cuando: 'el request llega sin token, con la firma alterada, con alg "none", firmado con otra clave, vencido o con el refresh token en lugar del access token',
		entonces: 'la API responde 401 sin devolver datos. Un token de cliente con el claim rol=ADMIN tampoco da permisos, porque el rol se lee de la base (403)',
		como: 'Script contra nginx (https://localhost). Los tokens alterados se arman en el test. Como control, un token re-firmado con la clave real y vigente da 200: eso confirma que el armado del test es correcto.',
		junit: ['SeguridadEndurecimientoTest · losEndpointsPrivadosSiguenPidiendoToken'],
		refs: 'OWASP Top 10:2025 A07 · API2:2023 · ASVS 5.0 V9 (tokens autocontenidos)',
	},
	{
		id: 'SEC-02',
		tipo: 'Web/API',
		origen: 'Ya hecho',
		origenDetalle: 'LoginRateLimitFilter (commit "mejoras de seguridad", 11/09).',
		responsable: 'Julián Mauro',
		dado: 'el endpoint público de login',
		cuando: 'una misma IP falla el login LOGIN_MAX_INTENTOS veces (50 en el Docker de la clase, 5 por defecto)',
		entonces: 'el intento siguiente responde 429 con Retry-After sin llegar a validar credenciales, y las demás IPs siguen pudiendo entrar',
		como: 'Directo al backend (127.0.0.1:8080) con una IP de documentación en X-Forwarded-For, para que el bloqueo no caiga sobre la IP real, que con Docker Desktop es la misma para toda la clase. Después se repite por nginx para ver que ese header no se puede falsificar desde afuera.',
		junit: ['SeguridadEndurecimientoTest · bloqueaElLoginTrasCincoIntentosFallidos', 'SeguridadEndurecimientoTest · otraIpNoQuedaAfectadaPorElBloqueoAjeno'],
		observacion: 'El puerto 8080 directo confía en X-Forwarded-For: con IPs falsas rotativas se podría esquivar el límite. Hoy no es explotable desde la red porque ese puerto solo escucha en 127.0.0.1, y nginx pisa el header (lo confirma el último check).',
		refs: 'OWASP Top 10:2025 A07 · API4:2023 · ASVS 5.0 V6 (autenticación)',
	},
	{
		id: 'SEC-03',
		tipo: 'Web/API',
		origen: 'Ya hecho',
		origenDetalle: '@PreAuthorize por rol. Hoy se agregó el panel de Usuarios: alta de clientes y admins solo para ADMIN, password fuerte para admins y auditoría.',
		responsable: 'Agustín Pulido',
		dado: 'un usuario CLIENTE o un request sin sesión',
		cuando: 'intenta usar funciones de admin (listar usuarios, tomar tickets, crear un usuario con rol ADMIN) o se registra mandando "rol":"ADMIN"',
		entonces: 'recibe 403 (401 sin sesión) y el registro público crea siempre un CLIENTE. Solo un ADMIN crea otro ADMIN, con contraseña de 12 caracteres o más con letras y números, y el alta queda en el log de auditoría (solo ids)',
		como: 'Script contra nginx + 4 tests JUnit nuevos + prueba manual del panel en el navegador: el formulario no deja crear un admin con contraseña débil, el alta funciona y queda auditada, y un cliente que entra a /admin/usuarios vuelve al inicio.',
		junit: [
			'AltaDeAdminsTest · elRegistroPublicoIgnoraElRolAdmin',
			'AltaDeAdminsTest · unClienteNoPuedeCrearUsuarios',
			'AltaDeAdminsTest · sinTokenNoSeCreanUsuarios',
			'AltaDeAdminsTest · unAdminCreaOtroAdminSoloConPasswordFuerte',
		],
		capturas: [
			['panel-usuarios.jpg', 'Panel de admin → Usuarios. El usuario "Prueba Seguridad INTRUSO", que se registró mandando "rol":"ADMIN", quedó como Cliente.'],
			['panel-admin-password-debil.jpg', 'Alta de un admin con una contraseña de 9 caracteres: el formulario avisa y deshabilita el botón. El backend también la rechaza (400).'],
		],
		refs: 'OWASP Top 10:2025 A01 · API5:2023 · API3:2023 (mass assignment) · ASVS 5.0 V8 (autorización)',
	},
	{
		id: 'SEC-04',
		tipo: 'Web/API',
		origen: 'Ya hecho',
		origenDetalle: 'Control de propiedad en UsuarioService y PagoService.',
		responsable: 'Julián Mauro',
		dado: 'dos clientes, A y B',
		cuando: 'A pide por id los datos o el pago de B, intenta operar ese pago o pide un id que no existe',
		entonces: 'la API responde 403 en todos los casos (también con ids inexistentes, para no permitir enumerar qué ids existen), y los listados solo traen recursos propios',
		como: 'Script contra nginx: B contrata un plan para tener un pago propio y A intenta leerlo y rechazarlo.',
		junit: [],
		refs: 'OWASP Top 10:2025 A01 · API1:2023 (BOLA) · ASVS 5.0 V8',
	},
	{
		id: 'SEC-05',
		tipo: 'Web/API',
		origen: 'Ya hecho en la API · nginx no contemplado',
		origenDetalle: 'Los headers los arma SecurityConfig. Para el front que sirve nginx no se había pensado nada.',
		responsable: 'Agustín Pulido',
		dado: 'cualquier respuesta que recibe el navegador, de la API o del front',
		cuando: 'se inspeccionan los headers de la respuesta',
		entonces: 'incluyen HSTS, CSP, X-Frame-Options, X-Content-Type-Options y Referrer-Policy, el servidor no publica su versión y HTTP redirige a HTTPS',
		como: 'Script: GET a https://localhost/api/ping y a https://localhost/, y GET por http://localhost (puerto 80).',
		junit: [],
		hallazgo: 'La API manda 4 de los 5 headers. Falta HSTS porque nginx le habla al backend por HTTP y Spring solo agrega HSTS en requests seguros. El index.html del front no manda ninguno de los 5. El puerto 80 sirve la app por HTTP sin redirigir a HTTPS. nginx no publica su versión (OK).',
		refs: 'OWASP Top 10:2025 A02 · API8:2023 · ASVS 5.0 V3 (seguridad del frontend web)',
	},
	{
		id: 'SEC-06',
		tipo: 'Web/API',
		origen: 'Ya hecho: ocultar detalles · RFC 9457 no contemplado',
		origenDetalle: 'GlobalExceptionHandler y server.error.include-stacktrace=never en producción.',
		responsable: 'Julián Mauro',
		dado: 'un request inválido: JSON mal formado, id con formato inválido, recurso inexistente o validación fallida',
		cuando: 'la API responde con error',
		entonces: 'la respuesta no expone stack traces ni nombres de clases y usa el formato Problem Details (application/problem+json con type, title, status y detail)',
		como: 'Script contra nginx con los cuatro tipos de error.',
		junit: [],
		hallazgo: 'Ningún error filtra detalles internos (4/4). Ninguno usa RFC 9457 (0/4): responden application/json y además con dos formatos distintos, {status, message} para los errores propios y {timestamp, status, error, path} para los de Spring.',
		refs: 'OWASP Top 10:2025 A10 · ASVS 5.0 V16 (manejo de errores) · RFC 9457',
	},
	{
		id: 'SEC-07',
		tipo: 'Integración (mensajería JMS)',
		origen: 'Ya hecho',
		origenDetalle: 'ChatService.validarParticipante, antes de leer o publicar en la cola chat.p2p.',
		responsable: 'Agustín Pulido',
		dado: 'un ticket de soporte con el chat abierto entre el cliente A y el admin que lo tomó',
		cuando: 'otro cliente (B) o un admin que no tomó el ticket intenta leer el historial, consumir los mensajes nuevos de la cola chat.p2p o escribir',
		entonces: 'recibe 403: solo los dos participantes acceden al chat',
		como: 'Script contra nginx: el admin toma el ticket de A, A escribe y después B y un segundo admin prueban entrar.',
		junit: [],
		refs: 'OWASP Top 10:2025 A01 · API1:2023 · ASVS 5.0 V8',
	},
	{
		id: 'SEC-08',
		tipo: 'Integración (mensajería JMS)',
		origen: 'Ya hecho: paquetes confiables · credenciales del broker no contempladas',
		origenDetalle: 'setTrustedPackages en JmsConfig.',
		responsable: 'Julián Mauro',
		dado: 'el consumidor de la cola tickets.nuevos',
		cuando: 'llega un mensaje con un tipo fuera de los paquetes confiables, con JSON mal formado o sin la propiedad _tipo',
		entonces: 'el mensaje no se deserializa y termina en la cola de errores (ActiveMQ.DLQ) después de los reintentos, el consumidor sigue activo y los mensajes legítimos se siguen procesando. Además, el broker no acepta credenciales por defecto',
		como: 'Se publicaron los 3 mensajes en tickets.nuevos por la API REST de ActiveMQ (127.0.0.1:8161) y se midieron las colas antes y después. Después se creó un ticket legítimo y se verificó en la base que se procesó.',
		junit: ['JmsConfigTest · rechazaTiposFueraDeLosPaquetesDeMensajeria'],
		hallazgo: 'Los 3 mensajes terminaron en la DLQ sin afectar al consumidor. Pero la consola y la API REST de ActiveMQ aceptan admin/admin: el .env no define ACTIVEMQ_USER/ACTIVEMQ_PASSWORD y ValidacionSecretosConfig no revisa esa contraseña. Lo mitiga que el broker solo escucha en 127.0.0.1.',
		extraTranscript: /trusted packages|type id property/,
		refs: 'OWASP Top 10:2025 A08 (deserialización insegura) y A02 (credenciales por defecto) · ASVS 5.0 V1 (deserialización segura) y V13 (configuración)',
	},
	{
		id: 'SEC-09',
		tipo: 'Datos sensibles',
		origen: 'Ya hecho',
		origenDetalle: 'BCryptPasswordEncoder y UsuarioResponse sin campo password.',
		responsable: 'Agustín Pulido',
		dado: 'cualquier usuario del sistema',
		cuando: 'se guarda su contraseña o se consultan sus datos por la API',
		entonces: 'en la base solo queda un hash BCrypt ($2a$, 60 caracteres), ningún usuario tiene la contraseña sin hashear y ninguna respuesta (registro, /me, listado de admin) incluye la contraseña ni el hash',
		como: 'Consulta a PostgreSQL con docker exec + psql (solo el prefijo y el largo del hash, nunca el hash completo) y revisión de las respuestas de la API.',
		junit: [],
		refs: 'OWASP Top 10:2025 A04 · ASVS 5.0 V11 (criptografía) · Ley 25.326, art. 9',
	},
	{
		id: 'SEC-10',
		tipo: 'Datos sensibles',
		origen: 'No contemplado',
		origenDetalle: 'No lo habíamos pensado. La auditoría de altas que se agregó hoy registra solo ids.',
		responsable: 'Julián Mauro',
		dado: 'el uso normal de la app: registro, login correcto y fallido, tickets, chat y alta de admins',
		cuando: 'se revisan los logs del backend (docker logs)',
		entonces: 'no aparece ninguna contraseña, ningún token ni datos personales (emails) de los usuarios',
		como: 'Al terminar los demás tests se buscaron en los logs del backend, desde el inicio de la corrida, las contraseñas usadas (válidas, débiles y erróneas), los tokens y los emails de los usuarios de prueba.',
		junit: [],
		hallazgo: 'Ninguna contraseña ni token aparece en los logs. El email del cliente A sí aparece, porque TicketListener loguea completo el motivo del ticket, que es texto libre, y el test escribió el email ahí, como haría un usuario real ("escríbanme a …").',
		extraTranscript: /TicketListener/,
		refs: 'OWASP Top 10:2025 A09 · ASVS 5.0 V16 y V14 (protección de datos) · Ley 25.326, arts. 9 y 10',
	},
];

// ---- Armado ----------------------------------------------------------------------------

const porId = Object.fromEntries(resumen.map((r) => [r.id, r]));
const totalChecks = resultados.length;
const checksOk = resultados.filter((r) => r.ok).length;
const cumplen = resumen.filter((r) => r.veredicto === 'CUMPLE').map((r) => r.id);
const parciales = resumen.filter((r) => r.veredicto === 'CUMPLE PARCIAL').map((r) => r.id);
const noCumplen = resumen.filter((r) => r.veredicto === 'NO CUMPLE').map((r) => r.id);

const claseVeredicto = (v) => (v === 'CUMPLE' ? 'ok' : v === 'NO CUMPLE' ? 'mal' : 'parcial');
const pill = (v) => `<span class="pill ${claseVeredicto(v)}">${esc(v)}</span>`;

const filasMatriz = CRITERIOS.map((c) => {
	const r = porId[c.id];
	return `<tr>
		<td class="id">${c.id}</td>
		<td><strong>${esc(r.descripcion)}</strong><div class="sub">${esc(c.refs)}</div></td>
		<td>${esc(c.tipo)}</td>
		<td>${esc(c.origen)}</td>
		<td>${esc(c.responsable)}</td>
		<td class="centro">${r.checks - r.fallas}/${r.checks}</td>
		<td>${pill(r.veredicto)}</td>
	</tr>`;
}).join('\n');

function detalle(c) {
	const r = porId[c.id];
	const checks = resultados.filter((x) => x.id === c.id).map((x) => `<tr class="${x.ok ? '' : 'falla'}">
			<td class="marca">${x.ok ? '✔' : '✘'}</td>
			<td>${esc(x.caso)}</td>
			<td>${esc(x.esperado)}</td>
			<td class="mono">${esc(x.obtenido)}${x.nota ? `<div class="sub">${esc(x.nota)}</div>` : ''}</td>
		</tr>`).join('\n');

	const extra = c.extraTranscript
		? transcript.split(/\r?\n/).map((l) => l.trim())
			// Solo las lineas de log copiadas: no los checks ni las notas del script.
			.filter((l) => c.extraTranscript.test(l) && !/^(\[|esperado:|\()/.test(l))
		: [];
	const extraTranscriptHtml = extra.length
		? `<p class="etiqueta">Extracto del log del backend</p><pre>${esc([...new Set(extra)].join('\n'))}</pre>`
		: '';

	const capturas = (c.capturas ?? []).map(([archivo, pie]) => `<figure>
			<img src="evidencias/${archivo}" alt="${esc(pie)}">
			<figcaption>${esc(pie)}</figcaption>
		</figure>`).join('\n');

	return `<section class="criterio">
		<header>
			<h3><span class="id">${c.id}</span> ${esc(r.descripcion)}</h3>
			${pill(r.veredicto)}
		</header>
		<p class="meta">${esc(c.tipo)} · <strong>${esc(c.origen)}</strong> — ${esc(c.origenDetalle)} · Responsable: ${esc(c.responsable)} · Etiqueta: seguridad</p>
		<div class="gwt">
			<p><b>Dado</b> ${esc(c.dado)},</p>
			<p><b>Cuando</b> ${esc(c.cuando)},</p>
			<p><b>Entonces</b> ${esc(c.entonces)}.</p>
		</div>
		<p><span class="etiqueta">Cómo se probó.</span> ${esc(c.como)}</p>
		${c.hallazgo ? `<p class="hallazgo"><span class="etiqueta">Resultado.</span> ${esc(c.hallazgo)}</p>` : ''}
		${c.observacion ? `<p class="observacion"><span class="etiqueta">Observación.</span> ${esc(c.observacion)}</p>` : ''}
		<table class="checks">
			<thead><tr><th></th><th>Caso</th><th>Esperado</th><th>Obtenido</th></tr></thead>
			<tbody>${checks}</tbody>
		</table>
		${c.junit.length ? `<p class="junit"><span class="etiqueta">JUnit (OK):</span> ${c.junit.map(esc).join(' · ')}</p>` : ''}
		${extraTranscriptHtml}
		${capturas}
		<p class="refs"><span class="etiqueta">Referencias:</span> ${esc(c.refs)}</p>
	</section>`;
}

const lista = (ids) => (ids.length ? ids.join(', ') : 'ninguno');

const html = `<!doctype html>
<html lang="es">
<head>
<meta charset="utf-8">
<title>Clase 11 · Grupo 3 · PeopleBikes · Matriz de seguridad</title>
<style>
	@page { size: A4; margin: 16mm 14mm 18mm; @bottom-right { content: "Página " counter(page) " de " counter(pages); font: 8pt "Segoe UI", sans-serif; color: #64748b; } @bottom-left { content: "Desarrollo de Aplicaciones II · Clase 11 · Grupo 3"; font: 8pt "Segoe UI", sans-serif; color: #64748b; } }
	:root { --tinta: #0b1626; --suave: #475569; --linea: #d5dde6; --acento: #0d9488; --fondo: #f1f5f9; --ok: #15803d; --okf: #dcfce7; --parcial: #b45309; --parcialf: #fef3c7; --mal: #b91c1c; --malf: #fee2e2; }
	* { box-sizing: border-box; }
	body { margin: 0; font: 9.5pt/1.45 "Segoe UI", "Calibri", sans-serif; color: var(--tinta); background: #fff; }
	h1 { font: 700 20pt/1.15 "Cambria", "Georgia", serif; margin: 0 0 4px; }
	h2 { font: 700 13pt/1.2 "Cambria", "Georgia", serif; margin: 22px 0 8px; padding-bottom: 4px; border-bottom: 2px solid var(--acento); }
	h3 { font-size: 11pt; margin: 0; }
	p { margin: 4px 0; }
	.portada { border-left: 5px solid var(--acento); padding: 2px 0 2px 14px; margin-bottom: 14px; }
	.portada .sub { font-size: 10pt; color: var(--suave); }
	.kpis { display: grid; grid-template-columns: repeat(4, 1fr); gap: 8px; margin: 12px 0; }
	.kpi { background: var(--fondo); border-radius: 6px; padding: 8px 10px; }
	.kpi b { display: block; font-size: 16pt; line-height: 1.1; }
	.kpi span { font-size: 8.5pt; color: var(--suave); }
	.nota { background: var(--fondo); border-radius: 6px; padding: 8px 12px; margin: 8px 0; }
	ul { margin: 4px 0; padding-left: 18px; }
	li { margin: 2px 0; }
	table { width: 100%; border-collapse: collapse; margin: 6px 0; }
	th, td { border-bottom: 1px solid var(--linea); padding: 4px 6px; text-align: left; vertical-align: top; }
	th { font-size: 8pt; text-transform: uppercase; letter-spacing: .04em; color: var(--suave); background: var(--fondo); }
	tr { break-inside: avoid; }
	.matriz td { font-size: 8.5pt; }
	.id { font-weight: 700; white-space: nowrap; color: var(--acento); }
	.centro { text-align: center; }
	.sub { font-size: 7.5pt; color: var(--suave); margin-top: 2px; }
	.pill { display: inline-block; white-space: nowrap; font-size: 7.5pt; font-weight: 700; padding: 2px 7px; border-radius: 999px; }
	.pill.ok { background: var(--okf); color: var(--ok); }
	.pill.parcial { background: var(--parcialf); color: var(--parcial); }
	.pill.mal { background: var(--malf); color: var(--mal); }
	.criterio { border: 1px solid var(--linea); border-radius: 8px; padding: 10px 12px; margin: 0 0 12px; }
	.criterio header { display: flex; justify-content: space-between; align-items: baseline; gap: 10px; }
	.meta { font-size: 8.5pt; color: var(--suave); }
	.gwt { background: var(--fondo); border-radius: 6px; padding: 6px 10px; margin: 6px 0; }
	.gwt b { color: var(--acento); }
	.etiqueta { font-weight: 700; }
	.hallazgo { border-left: 3px solid var(--parcial); padding-left: 8px; }
	.observacion { border-left: 3px solid var(--suave); padding-left: 8px; }
	.checks td { font-size: 8pt; }
	.checks .marca { width: 16px; font-weight: 700; color: var(--ok); }
	.checks tr.falla .marca { color: var(--mal); }
	.checks tr.falla td { background: #fff7f7; }
	.mono, pre { font-family: "Cascadia Mono", "Consolas", monospace; }
	.mono { font-size: 7.5pt; word-break: break-word; }
	pre { font-size: 7pt; line-height: 1.35; background: var(--fondo); border-radius: 6px; padding: 8px 10px; white-space: pre-wrap; word-break: break-word; margin: 6px 0; }
	.junit, .refs { font-size: 8.5pt; color: var(--suave); }
	figure { margin: 8px 0; break-inside: avoid; }
	figure img { width: 72%; border: 1px solid var(--linea); border-radius: 6px; display: block; }
	figcaption { font-size: 8pt; color: var(--suave); margin-top: 3px; }
	.salto { break-before: page; }
	.anexo pre { font-size: 6.6pt; }
</style>
</head>
<body>

<div class="portada">
	<h1>Matriz de criterios de seguridad · PeopleBikes</h1>
	<p class="sub">Desarrollo de Aplicaciones II · Clase 11 · Taller de seguridad de aplicaciones</p>
	<p class="sub"><strong>Grupo 3:</strong> Agustín Pulido y Julián Mauro · Tests ejecutados el ${esc(fecha)}</p>
</div>

<div class="kpis">
	<div class="kpi"><b>10/10</b><span>criterios verificados con tests ejecutados (la consigna pide 3 o más)</span></div>
	<div class="kpi"><b>${cumplen.length}</b><span>cumplen: ${esc(lista(cumplen))}</span></div>
	<div class="kpi"><b>${parciales.length}</b><span>cumplen parcialmente: ${esc(lista(parciales))}</span></div>
	<div class="kpi"><b>${checksOk}/${totalChecks}</b><span>checks automáticos OK, más 10/10 tests JUnit</span></div>
</div>

<div class="nota">
	<ul>
		<li><strong>Distribución:</strong> 6 criterios web/API (SEC-01 a SEC-06), 2 de integración por mensajería JMS con ActiveMQ (SEC-07 y SEC-08; el sistema no usa SOAP) y 2 de datos sensibles (SEC-09 y SEC-10; no hay app mobile).</li>
		<li><strong>Origen:</strong> "Ya hecho" marca la seguridad que existía antes del taller (diseño original y los commits "mejoras de seguridad" del 11 y 12/09). "No contemplado" marca lo que no habíamos pensado. En los dos casos se informa el resultado tal como salió del test, sin corregir nada antes de medir.</li>
		<li><strong>Jira:</strong> el grupo no usa Jira. Cada criterio queda registrado en esta matriz con su ID SEC-xx, la etiqueta "seguridad" y un responsable.</li>
		<li><strong>Verificación con IA:</strong> los tests los propuso y los ejecutó <strong>Claude Opus 5.5 con esfuerzo máximo</strong>, en lugar de Fable 5.1 como pedía la consigna. El veredicto de cada criterio sale del test ejecutado, no de la propuesta del modelo.</li>
		${noCumplen.length ? `<li><strong>No cumplen:</strong> ${esc(lista(noCumplen))}.</li>` : ''}
	</ul>
</div>

<h2>Matriz</h2>
<table class="matriz">
	<thead><tr><th>ID</th><th>Criterio y referencias</th><th>Tipo</th><th>Origen</th><th>Responsable</th><th>Checks</th><th>Veredicto</th></tr></thead>
	<tbody>
${filasMatriz}
	</tbody>
</table>

<h2>Qué se hizo</h2>
<ul>
	<li><strong>Panel de Usuarios (nuevo).</strong> Sección "Cuentas → Usuarios" en el panel de administración. Lista las cuentas y permite crear clientes y admins. Solo entra un ADMIN: la ruta está protegida en el front y <code>POST /api/usuarios</code> exige el rol ADMIN en el backend. Para crear un admin se pide una contraseña de 12 caracteres o más, con letras y números, validada en el front y en el backend, con confirmación. La contraseña no queda en el formulario al cerrarlo, y cada alta se registra en el log de auditoría con el id de quién la hizo, sin emails ni contraseñas.</li>
	<li><strong>Tests automáticos contra la app en Docker</strong> (<code>seguridad/tests-seguridad.mjs</code>): ${totalChecks} checks sobre los 10 criterios. Entran por nginx con HTTPS como un usuario real, salvo la fuerza bruta (backend directo con una IP falsa), la mensajería (API REST de ActiveMQ) y la base y los logs (<code>docker exec</code> / <code>docker logs</code>).</li>
	<li><strong>Tests JUnit:</strong> 4 nuevos (<code>AltaDeAdminsTest</code>) y 6 que ya existían (<code>SeguridadEndurecimientoTest</code> y <code>JmsConfigTest</code>). Pasan los 10.</li>
	<li><strong>Datos de prueba:</strong> las cuentas que crearon los tests (emails <code>sec-*@grupo3.test</code>) se dieron de baja al terminar. En <code>ActiveMQ.DLQ</code> quedan los mensajes inválidos publicados por SEC-08, como evidencia.</li>
	<li><strong>Evidencia completa:</strong> <code>seguridad/evidencias/</code>, con la salida del script (anexo B), el resumen JUnit (anexo A), <code>resultados.json</code> y las capturas del panel.</li>
</ul>

<h2 class="salto">Detalle por criterio</h2>
${CRITERIOS.map(detalle).join('\n')}

<div class="anexo salto">
	<h2>Anexo A · Tests JUnit</h2>
	<pre>${esc(junit)}</pre>
	<h2>Anexo B · Salida completa de los tests contra Docker</h2>
	<pre>${esc(transcript)}</pre>
</div>

</body>
</html>
`;

const rutaHtml = aqui('./informe.html');
writeFileSync(rutaHtml, html);
console.log(`HTML: ${fileURLToPath(rutaHtml)}`);

const navegadores = [
	'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe',
	'C:/Program Files/Microsoft/Edge/Application/msedge.exe',
	'C:/Program Files/Google/Chrome/Application/chrome.exe',
];
const navegador = navegadores.find((n) => existsSync(n));
if (!navegador) {
	console.log('No se encontró Edge ni Chrome: abrí el HTML y usá "Imprimir → Guardar como PDF".');
	process.exit(0);
}

const rutaPdf = fileURLToPath(aqui('../Clase11_Grupo3_PeopleBikes_Seguridad.pdf'));
execFileSync(navegador, [
	'--headless=new',
	'--disable-gpu',
	'--no-pdf-header-footer',
	`--print-to-pdf=${rutaPdf}`,
	pathToFileURL(fileURLToPath(rutaHtml)).href,
], { stdio: 'ignore' });
console.log(`PDF: ${rutaPdf}`);
