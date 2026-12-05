// Registro Municipal de Habilitaciones: simula al sistema legado con el que se integra
// PeopleBikes. Publica su WSDL y contesta SOAP 1.1. Que responde depende de la direccion
// consultada, para poder mostrar cada caso en la demo:
//
//   contiene "zona protegida" -> Fault de negocio (rechazada)
//   contiene "falla"          -> Fault tecnico
//   contiene "demora"         -> no contesta durante 20 segundos
//   cualquier otra            -> habilitada
import http from 'node:http';
import { readFileSync } from 'node:fs';

const leer = (archivo) => readFileSync(new URL(archivo, import.meta.url), 'utf8');
const WSDL = leer('habilitaciones.wsdl');
const HABILITADA = leer('respuestas/habilitada.xml');
const RECHAZADA = leer('respuestas/rechazada.xml');
const ERROR_TECNICO = leer('respuestas/error-tecnico.xml');

function responder(res, estado, xml) {
	res.writeHead(estado, { 'Content-Type': 'text/xml; charset=utf-8' });
	res.end(xml);
}

function habilitada(direccion) {
	// El mismo lugar recibe siempre el mismo expediente.
	const numero = [...direccion].reduce((total, letra) => (total * 31 + letra.codePointAt(0)) % 100000, 7);
	const vence = new Date();
	vence.setFullYear(vence.getFullYear() + 1);
	return HABILITADA.replace('{{expediente}}', `EX-${String(numero).padStart(5, '0')}`).replace(
		'{{vence}}',
		vence.toISOString().slice(0, 10),
	);
}

const servidor = http.createServer((req, res) => {
	if (req.method === 'GET') {
		responder(res, 200, WSDL);
		return;
	}
	let cuerpo = '';
	req.on('data', (parte) => {
		cuerpo += parte;
		if (cuerpo.length > 20_000) req.destroy();
	});
	req.on('end', () => {
		const direccion = /<(?:\w+:)?direccion>([^<]+)</.exec(cuerpo)?.[1].toLowerCase();
		console.log(`consulta: ${direccion ?? '(invalida)'}`);
		if (!direccion || direccion.includes('falla')) responder(res, 500, ERROR_TECNICO);
		else if (direccion.includes('zona protegida')) responder(res, 500, RECHAZADA);
		else if (direccion.includes('demora')) setTimeout(() => responder(res, 200, habilitada(direccion)), 20_000);
		else responder(res, 200, habilitada(direccion));
	});
});

servidor.listen(8090, () => console.log('registro municipal en http://localhost:8090/habilitaciones?wsdl'));
process.on('SIGTERM', () => process.exit(0));
