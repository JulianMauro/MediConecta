import type { ErrorMigracion, ReporteMigracion } from '../../types/dto';
import { plural } from '../../lib/plural';
import { cantidadModulo, rutaLegible } from './textos';

interface Props {
	reporte: ReporteMigracion;
}

/**
 * Lo que encontro la revision: que secciones trae el archivo y todos los problemas
 * juntos, con la ruta al dato, para corregir el export de una sola vez.
 */
export function ReporteRevision({ reporte }: Props) {
	const cantidadErrores = reporte.errores.length + reporte.erroresOmitidos;

	return (
		<>
			{reporte.valido ? (
				<p className="aviso aviso-ok">
					El archivo está listo para migrar. Todavía no se escribió nada: revisá lo que se va a crear y
					ejecutá la migración.
				</p>
			) : (
				<p className="aviso aviso-alerta">
					{plural(cantidadErrores, 'problema', 'problemas')} en el archivo. Corregí el export y volvé a
					subirlo: hasta que no quede ninguno no se puede migrar.
				</p>
			)}

			{(reporte.empresa || reporte.modulos.length > 0) && (
				<div className="subpanel">
					{reporte.empresa && (
						<dl className="detalle">
							<dt>Empresa</dt>
							<dd>{reporte.empresa}</dd>
						</dl>
					)}
					<p className="ayuda">Secciones que trae el archivo:</p>
					<ul className="chips" aria-label="Secciones detectadas">
						{reporte.modulos.map((m) => (
							<li key={m.modulo} className="chip">
								{cantidadModulo(m.modulo, m.filas)}
							</li>
						))}
						{reporte.modulos.length === 0 && <li className="tabla-vacia">Ninguna.</li>}
					</ul>
				</div>
			)}

			{reporte.errores.length > 0 && (
				<TablaProblemas titulo="Problemas" problemas={reporte.errores} />
			)}
			{reporte.erroresOmitidos > 0 && (
				<p className="ayuda">
					Y {plural(reporte.erroresOmitidos, 'problema más', 'problemas más')} que no se muestran: corregí estos
					y volvé a revisar.
				</p>
			)}

			{reporte.advertencias.length > 0 && (
				<TablaProblemas
					titulo="Advertencias"
					descripcion="No frenan la migración, pero conviene leerlas antes."
					problemas={reporte.advertencias}
				/>
			)}
		</>
	);
}

interface TablaProps {
	titulo: string;
	descripcion?: string;
	problemas: ErrorMigracion[];
}

export function TablaProblemas({ titulo, descripcion, problemas }: TablaProps) {
	return (
		<div className="bloque-migracion">
			<h3>{titulo}</h3>
			{descripcion && <p className="ayuda">{descripcion}</p>}
			<div className="tabla-scroll">
				<table className="tabla tabla-apilable" role="table">
					<caption className="solo-lectores">{titulo}</caption>
					<thead role="rowgroup">
						<tr role="row">
							<th scope="col" role="columnheader">Dónde</th>
							<th scope="col" role="columnheader">Qué pasa</th>
						</tr>
					</thead>
					<tbody role="rowgroup">
						{problemas.map((p, i) => (
							<tr role="row" key={`${p.ruta}-${i}`}>
								<td role="cell" data-label="Dónde">
									<code>{rutaLegible(p.ruta)}</code>
								</td>
								<td role="cell" data-label="Qué pasa">
									{p.mensaje}
								</td>
							</tr>
						))}
					</tbody>
				</table>
			</div>
		</div>
	);
}
