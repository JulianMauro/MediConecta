import { formatearValor, type Formato } from '../../lib/formato';
import type { FilaRankingDto } from '../../types/dto';

interface Props {
	filas: FilaRankingDto[];
	formato: Formato;
	/** Encabezado de la columna del valor. */
	columna?: string;
}

/** Ranking como tabla: para listas donde importa leer cada nombre completo (rutas, usuarios, bicis). */
export function TablaRanking({ filas, formato, columna = 'Valor' }: Props) {
	return (
		<div className="tabla-scroll">
			<table className="tabla-reporte">
				<thead>
					<tr>
						<th scope="col">#</th>
						<th scope="col">Nombre</th>
						<th scope="col" className="numero">
							{columna}
						</th>
					</tr>
				</thead>
				<tbody>
					{filas.map((f, i) => (
						<tr key={`${f.id ?? 'x'}-${f.etiqueta}`}>
							<td>{i + 1}</td>
							<td>{f.etiqueta}</td>
							<td className="numero">{formatearValor(formato, f.valor)}</td>
						</tr>
					))}
				</tbody>
			</table>
		</div>
	);
}
