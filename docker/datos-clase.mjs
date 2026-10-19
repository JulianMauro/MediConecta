// Carga los datos para probar la app en clase, por la API (respeta todas las
// validaciones del sistema, igual que si lo hiciera un admin desde la pantalla):
//
//   - 1 almacen ("Deposito Clase"), de donde salen las bicis
//   - 4 estaciones con 10 anclajes cada una
//   - 20 bicis, BICI-001 a BICI-020: 5 ancladas en cada estacion (quedan 5 lugares libres)
//   - 1 membresia "Plan Clase": 100 viajes por dia, sin espera entre viajes, 60 min por viaje
//
// No choca con lo que se genera solo: el unico dato automatico es el usuario ADMIN
// (AdminInicialSeeder), y este script no crea usuarios: lo USA para loguearse. Tampoco
// choca con docker/datos-prueba.sh (bicis PB-xxx, estaciones Plaza de Mayo, Obelisco y
// Plaza Italia): los codigos y los nombres son otros.
//
// Uso, con la app levantada (docker compose up -d), desde la carpeta del repo:
//   node docker/datos-clase.mjs
//
// Lee ADMIN_EMAIL y ADMIN_PASSWORD del .env de la raiz (o de variables de entorno).
// Si los datos ya estan cargados no hace nada: se puede correr dos veces sin duplicar.

import { readFileSync } from 'node:fs';

// ---- Configuracion ----------------------------------------------------------

function leerEnv() {
	try {
		const texto = readFileSync(new URL('../.env', import.meta.url), 'utf8');
		return Object.fromEntries(
			texto
				.split(/\r?\n/)
				.map((l) => l.trim())
				.filter((l) => l && !l.startsWith('#') && l.includes('='))
				.map((l) => {
					const i = l.indexOf('=');
					return [l.slice(0, i).trim(), l.slice(i + 1).trim().replace(/^["']|["']$/g, '')];
				}),
		);
	} catch {
		return {}; // sin .env: se usan los defaults de docker-compose.yml
	}
}

const env = { ...leerEnv(), ...process.env };
const API = env.API ?? 'http://localhost:8080/api';
const ADMIN_EMAIL = env.ADMIN_EMAIL || 'admin@mediconecta.com';
const ADMIN_PASSWORD = env.ADMIN_PASSWORD || 'admin1234';

const ALMACEN = { nombre: 'Deposito Clase', direccion: 'Av. Independencia 1000, CABA', capacidad: 40 };

// Coordenadas incluidas: asi aparecen en el mapa aunque no haya key de Google.
const ESTACIONES = [
	{ nombre: 'UADE Monserrat', direccion: 'Lima 757, CABA', latitud: -34.617, longitud: -58.3816 },
	{ nombre: 'Congreso', direccion: 'Av. Entre Rios 50, CABA', latitud: -34.6095, longitud: -58.3926 },
	{ nombre: 'Puerto Madero', direccion: 'Av. Alicia Moreau de Justo 1100, CABA', latitud: -34.6118, longitud: -58.3634 },
	{ nombre: 'San Telmo', direccion: 'Defensa 1000, CABA', latitud: -34.6205, longitud: -58.3717 },
];
const ANCLAJES_POR_ESTACION = 10;
const BICIS_POR_ESTACION = 5;

const MEMBRESIA = {
	nombre: 'Plan Clase',
	tipo: 'MENSUAL', // dura 30 dias
	tiempoPermitidoMinutos: 60,
	precio: 0,
	tarifaMinutoExtra: 10,
	viajesPorDia: 100,
	tiempoEsperaMinutos: 0, // 0 = se puede sacar otra bici apenas se devuelve la anterior
};

const codigoBici = (n) => `BICI-${String(n).padStart(3, '0')}`;
const TOTAL_BICIS = ESTACIONES.length * BICIS_POR_ESTACION;
const CODIGOS = Array.from({ length: TOTAL_BICIS }, (_, i) => codigoBici(i + 1));

// ---- Cliente HTTP -----------------------------------------------------------

let token = null;

async function api(metodo, ruta, cuerpo) {
	let res;
	try {
		res = await fetch(API + ruta, {
			method: metodo,
			headers: {
				'Content-Type': 'application/json',
				...(token ? { Authorization: `Bearer ${token}` } : {}),
			},
			body: cuerpo === undefined ? undefined : JSON.stringify(cuerpo),
		});
	} catch {
		throw new Error(
			`No se pudo conectar con ${API}. ¿Esta levantada la app? (docker compose up -d, y esperar a que el backend este "healthy")`,
		);
	}
	const texto = await res.text();
	const datos = texto ? JSON.parse(texto) : undefined;
	if (!res.ok) {
		const mensaje = datos?.message ?? datos?.error ?? texto;
		throw new Error(`${metodo} ${ruta} -> ${res.status}: ${mensaje}`);
	}
	return datos;
}

// ---- Carga ------------------------------------------------------------------

async function main() {
	console.log(`API: ${API}`);
	try {
		token = (await api('POST', '/auth/login', { email: ADMIN_EMAIL, password: ADMIN_PASSWORD })).accessToken;
	} catch (e) {
		throw new Error(
			`No se pudo entrar como admin (${ADMIN_EMAIL}). Revisa ADMIN_EMAIL y ADMIN_PASSWORD en el .env.\n  ${e.message}`,
		);
	}

	// Antes de crear nada: si algo ya existe, no se duplica ni se mezcla.
	const bicis = await api('GET', '/bicicletas');
	const estaciones = await api('GET', '/estaciones');
	const membresias = await api('GET', '/membresias');

	const bicisQueYaEstan = bicis.filter((b) => CODIGOS.includes(b.codigo)).map((b) => b.codigo);
	const estacionesQueYaEstan = estaciones
		.filter((e) => e.activa && ESTACIONES.some((n) => n.nombre === e.nombre))
		.map((e) => e.nombre);
	const membresiaYaEsta = membresias.some((m) => m.activa && m.nombre === MEMBRESIA.nombre);

	if (bicisQueYaEstan.length === TOTAL_BICIS && estacionesQueYaEstan.length === ESTACIONES.length && membresiaYaEsta) {
		console.log('Los datos de clase ya estaban cargados. No se hizo nada.');
		return;
	}
	if (bicisQueYaEstan.length || estacionesQueYaEstan.length || membresiaYaEsta) {
		throw new Error(
			'Hay datos de clase cargados a medias, no se toca nada para no duplicar:\n' +
				(bicisQueYaEstan.length ? `  bicis: ${bicisQueYaEstan.join(', ')}\n` : '') +
				(estacionesQueYaEstan.length ? `  estaciones: ${estacionesQueYaEstan.join(', ')}\n` : '') +
				(membresiaYaEsta ? `  membresia: ${MEMBRESIA.nombre}\n` : '') +
				'Para empezar de cero: docker compose down -v (BORRA toda la base) y volver a levantar.',
		);
	}

	const almacen = await api('POST', '/almacenes', ALMACEN);
	console.log(`almacen "${almacen.nombre}" (id ${almacen.id})`);

	const idsEstaciones = [];
	for (const e of ESTACIONES) {
		const estacion = await api('POST', '/estaciones', { ...e, capacidad: ANCLAJES_POR_ESTACION });
		for (let n = 1; n <= ANCLAJES_POR_ESTACION; n++) {
			await api('POST', `/estaciones/${estacion.id}/anclajes`, { numero: n });
		}
		idsEstaciones.push(estacion.id);
		console.log(`estacion "${estacion.nombre}" (id ${estacion.id}) con ${ANCLAJES_POR_ESTACION} anclajes`);
	}

	const idsBicis = [];
	for (const codigo of CODIGOS) {
		idsBicis.push((await api('POST', '/bicicletas', { codigo, almacenId: almacen.id })).id);
	}
	console.log(`${TOTAL_BICIS} bicis creadas: ${CODIGOS[0]} a ${CODIGOS.at(-1)}`);

	// Del almacen a cada estacion, como un traslado real: quedan ancladas y DISPONIBLES.
	for (const [i, idEstacion] of idsEstaciones.entries()) {
		const lote = idsBicis.slice(i * BICIS_POR_ESTACION, (i + 1) * BICIS_POR_ESTACION);
		await api('POST', '/movimientos-bicis', {
			origenAlmacenId: almacen.id,
			destinoEstacionId: idEstacion,
			bicicletaIds: lote,
		});
		const desde = CODIGOS[i * BICIS_POR_ESTACION];
		const hasta = CODIGOS[(i + 1) * BICIS_POR_ESTACION - 1];
		console.log(`  ${desde} a ${hasta} -> ${ESTACIONES[i].nombre}`);
	}

	const membresia = await api('POST', '/membresias', MEMBRESIA);
	console.log(
		`membresia "${membresia.nombre}" (id ${membresia.id}): ${membresia.viajesPorDia} viajes por dia, ` +
			`${membresia.tiempoEsperaMinutos} min de espera, ${membresia.tiempoPermitidoMinutos} min por viaje, $${membresia.precio}`,
	);
	console.log('\nListo. Cada alumno: registrarse, contratar "Plan Clase" en Planes, confirmar el pago en Mi cuenta y desbloquear una bici.');
}

main().catch((e) => {
	console.error(`\nError: ${e.message}`);
	process.exit(1);
});
