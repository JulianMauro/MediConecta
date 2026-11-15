import type { PuntoSerieDto } from '../../types/dto';

const ANCHO = 640;
const ALTO = 160;
const MARGEN = { izq: 28, der: 8, arr: 8, abajo: 22 };

/** "2026-11-14T19:00" -> "19:00" */
const hora = (periodo: string) => periodo.slice(11, 16);

/**
 * Usuarios con un viaje en curso, una foto por hora. SVG propio: para una sola serie no hace
 * falta una librería de gráficos (llega con los reportes). Tiene su vista como tabla.
 */
export function GraficoUsuariosEnViaje({ puntos }: { puntos: PuntoSerieDto[] }) {
	if (puntos.length === 0) {
		return <p className="texto-suave">Todavía no hay fotos horarias: se guarda una por hora y aparecerán acá.</p>;
	}

	const max = Math.max(1, ...puntos.map((p) => p.valor));
	const util = { w: ANCHO - MARGEN.izq - MARGEN.der, h: ALTO - MARGEN.arr - MARGEN.abajo };
	const x = (i: number) => MARGEN.izq + (puntos.length === 1 ? util.w / 2 : (i / (puntos.length - 1)) * util.w);
	const y = (v: number) => MARGEN.arr + util.h - (v / max) * util.h;

	const linea = puntos.map((p, i) => `${x(i)},${y(p.valor)}`).join(' ');
	const area = `${x(0)},${MARGEN.arr + util.h} ${linea} ${x(puntos.length - 1)},${MARGEN.arr + util.h}`;
	const paso = Math.max(1, Math.ceil(puntos.length / 6));

	return (
		<div className="grafico">
			<svg viewBox={`0 0 ${ANCHO} ${ALTO}`} role="img" aria-label="Usuarios en viaje por hora, últimas 24 horas">
				<line className="grafico-eje" x1={MARGEN.izq} x2={ANCHO - MARGEN.der} y1={MARGEN.arr + util.h} y2={MARGEN.arr + util.h} />
				<text className="grafico-texto" x={MARGEN.izq - 6} y={MARGEN.arr + 4} textAnchor="end">
					{max}
				</text>
				<text className="grafico-texto" x={MARGEN.izq - 6} y={MARGEN.arr + util.h} textAnchor="end">
					0
				</text>
				<polygon className="grafico-area" points={area} />
				<polyline className="grafico-linea" points={linea} fill="none" />
				{puntos.map((p, i) => (
					<circle key={p.periodo} className="grafico-punto" cx={x(i)} cy={y(p.valor)} r={3}>
						<title>{`${hora(p.periodo)} h: ${p.valor}`}</title>
					</circle>
				))}
				{puntos.map((p, i) =>
					i % paso === 0 ? (
						<text key={p.periodo} className="grafico-texto" x={x(i)} y={ALTO - 6} textAnchor="middle">
							{hora(p.periodo)}
						</text>
					) : null,
				)}
			</svg>
			<details className="grafico-tabla">
				<summary>Ver como tabla</summary>
				<table>
					<thead>
						<tr>
							<th>Hora</th>
							<th>Usuarios en viaje</th>
						</tr>
					</thead>
					<tbody>
						{puntos.map((p) => (
							<tr key={p.periodo}>
								<td>{hora(p.periodo)}</td>
								<td>{p.valor}</td>
							</tr>
						))}
					</tbody>
				</table>
			</details>
		</div>
	);
}
