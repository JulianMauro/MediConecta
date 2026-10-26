import type { MigracionResponse, ModuloMigracion } from '../../types/dto';
import { cantidadModulo } from './textos';

interface Props {
	migraciones: MigracionResponse[];
	cargando: boolean;
}

/** "1 plan · 2 estaciones · 3 bicicletas": solo lo que se creo. */
function resumenCreado(m: MigracionResponse): string {
	const creados: [ModuloMigracion, number][] = [
		['PLANES', m.planesCreados],
		['ESTACIONES', m.estacionesCreadas],
		['BICICLETAS', m.bicicletasCreadas],
		['USUARIOS', m.usuariosCreados],
	];
	const partes = creados.filter(([, n]) => n > 0).map(([modulo, n]) => cantidadModulo(modulo, n));
	return partes.length > 0 ? partes.join(' · ') : 'Nada';
}

/** Cada ejecucion, la ultima primero. Una revision (dry-run) no deja registro. */
export function HistorialMigraciones({ migraciones, cargando }: Props) {
	return (
		<section className="tarjeta" aria-labelledby="titulo-historial">
			<div className="tarjeta-encabezado">
				<div>
					<h2 id="titulo-historial">Historial</h2>
					<p className="ayuda">
						Cada ejecución queda registrada con el archivo (por su huella SHA-256), quién la hizo y qué creó. El
						contenido del archivo no se guarda.
					</p>
				</div>
			</div>

			<div className="tabla-scroll">
				<table className="tabla tabla-apilable" role="table">
					<caption className="solo-lectores">Migraciones ejecutadas</caption>
					<thead role="rowgroup">
						<tr role="row">
							<th scope="col" role="columnheader">Fecha</th>
							<th scope="col" role="columnheader">Empresa</th>
							<th scope="col" role="columnheader">Estado</th>
							<th scope="col" role="columnheader">Resultado</th>
							<th scope="col" role="columnheader">Ejecutó</th>
						</tr>
					</thead>
					<tbody role="rowgroup">
						{migraciones.map((m) => (
							<tr role="row" key={m.id}>
								<td role="cell" data-label="Fecha">
									{new Date(m.fecha).toLocaleString('es-AR', { dateStyle: 'short', timeStyle: 'short' })}
								</td>
								<td role="cell" data-label="Empresa">
									{m.empresa ?? 'Sin nombre'}
									{m.nombreArchivo && <span className="ayuda migracion-archivo">{m.nombreArchivo}</span>}
								</td>
								<td role="cell" data-label="Estado">
									{m.estado === 'EXITOSA' ? (
										<span className="pill pill-disponible">Completa</span>
									) : (
										<span className="pill pill-desactivada">Falló</span>
									)}
								</td>
								<td role="cell" data-label="Resultado">
									{m.estado === 'EXITOSA' ? resumenCreado(m) : m.motivoFallo}
								</td>
								<td role="cell" data-label="Ejecutó">
									{m.superadmin}
								</td>
							</tr>
						))}
						{migraciones.length === 0 && (
							<tr role="row">
								<td role="cell" colSpan={5} className="tabla-vacia">
									{cargando ? 'Cargando...' : 'Todavía no se ejecutó ninguna migración.'}
								</td>
							</tr>
						)}
					</tbody>
				</table>
			</div>
		</section>
	);
}
