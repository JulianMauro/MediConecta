import { DIAS, HORAS } from './diasHoras';

/**
 * Viajes por día de la semana (filas) y hora de inicio (columnas). Grilla de CSS, sin librería.
 * La intensidad es el porcentaje del máximo; cada celda dice su valor exacto en el tooltip y en
 * el texto para lectores de pantalla.
 */
export function MapaCalor({ celdas }: { celdas: number[][] }) {
	const maximo = Math.max(1, ...celdas.flat());

	return (
		<div className="mapa-calor-scroll">
			<div className="mapa-calor" role="table" aria-label="Viajes por día de la semana y hora">
				<div className="mapa-calor-fila" role="row">
					<span className="mapa-calor-dia" role="columnheader" />
					{HORAS.map((h) => (
						<span key={h} className="mapa-calor-hora" role="columnheader">
							{h % 3 === 0 ? String(h).padStart(2, '0') : ''}
						</span>
					))}
				</div>
				{DIAS.map((dia, d) => (
					<div key={dia} className="mapa-calor-fila" role="row">
						<span className="mapa-calor-dia" role="rowheader">
							{dia}
						</span>
						{HORAS.map((h) => {
							const n = celdas[d]?.[h] ?? 0;
							return (
								<span
									key={h}
									role="cell"
									className="mapa-calor-celda"
									title={`${dia} ${String(h).padStart(2, '0')} h: ${n} ${n === 1 ? 'viaje' : 'viajes'}`}
									style={{ ['--intensidad' as string]: `${Math.round((n / maximo) * 100)}%` }}
								>
									<span className="sr-only">{n}</span>
								</span>
							);
						})}
					</div>
				))}
			</div>
		</div>
	);
}
