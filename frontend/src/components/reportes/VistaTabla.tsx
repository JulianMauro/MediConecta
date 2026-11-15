interface Props {
	columnas: string[];
	filas: (string | number)[][];
}

/**
 * La misma información del gráfico como tabla: alternativa accesible (un lector de pantalla no
 * "lee" un SVG) y la forma de ver el valor exacto de cada punto.
 */
export function VistaTabla({ columnas, filas }: Props) {
	return (
		<div className="tabla-scroll">
			<table className="tabla-reporte">
				<thead>
					<tr>
						{columnas.map((c) => (
							<th key={c} scope="col">
								{c}
							</th>
						))}
					</tr>
				</thead>
				<tbody>
					{filas.map((fila, i) => (
						<tr key={i}>
							{fila.map((celda, j) => (
								<td key={j} className={j > 0 ? 'numero' : undefined}>
									{celda}
								</td>
							))}
						</tr>
					))}
				</tbody>
			</table>
		</div>
	);
}
