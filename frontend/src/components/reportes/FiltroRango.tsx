import { PRESETS, rangoDePreset, type PresetRango } from '../../lib/fechas';
import type { FiltroReporte } from '../../hooks/useFiltroReporte';

interface Props {
	filtro: FiltroReporte;
	onCambiar: (cambio: Partial<FiltroReporte>) => void;
	onPreset: (preset: PresetRango) => void;
}

const AGRUPACIONES: { valor: FiltroReporte['agrupar']; etiqueta: string }[] = [
	{ valor: '', etiqueta: 'Automático' },
	{ valor: 'HORA', etiqueta: 'Hora' },
	{ valor: 'DIA', etiqueta: 'Día' },
	{ valor: 'SEMANA', etiqueta: 'Semana' },
	{ valor: 'MES', etiqueta: 'Mes' },
];

/** Rango, agrupación y opciones. Todo vive en la URL (ver useFiltroReporte). */
export function FiltroRango({ filtro, onCambiar, onPreset }: Props) {
	const activo = PRESETS.find((p) => {
		const r = rangoDePreset(p.id);
		return r.desde === filtro.desde && r.hasta === filtro.hasta;
	})?.id;

	return (
		<form className="filtro-reporte" aria-label="Filtros del reporte" onSubmit={(e) => e.preventDefault()}>
			<div className="filtro-presets" role="group" aria-label="Rangos rápidos">
				{PRESETS.map((p) => (
					<button
						key={p.id}
						type="button"
						className={`boton-secundario boton-chico${activo === p.id ? ' activo' : ''}`}
						aria-pressed={activo === p.id}
						onClick={() => onPreset(p.id)}
					>
						{p.etiqueta}
					</button>
				))}
			</div>

			<div className="filtro-campos">
				<label>
					<span>Desde</span>
					<input
						type="date"
						value={filtro.desde}
						max={filtro.hasta}
						onChange={(e) => e.target.value && onCambiar({ desde: e.target.value })}
					/>
				</label>
				<label>
					<span>Hasta</span>
					<input
						type="date"
						value={filtro.hasta}
						min={filtro.desde}
						onChange={(e) => e.target.value && onCambiar({ hasta: e.target.value })}
					/>
				</label>
				<label>
					<span>Agrupar por</span>
					<select value={filtro.agrupar} onChange={(e) => onCambiar({ agrupar: e.target.value as FiltroReporte['agrupar'] })}>
						{AGRUPACIONES.map((a) => (
							<option key={a.valor} value={a.valor}>
								{a.etiqueta}
							</option>
						))}
					</select>
				</label>
			</div>

			<div className="filtro-opciones">
				<label className="filtro-check">
					<input type="checkbox" checked={filtro.comparar} onChange={(e) => onCambiar({ comparar: e.target.checked })} />
					Comparar con el período anterior
				</label>
				<label className="filtro-check">
					<input
						type="checkbox"
						checked={filtro.incluirPrueba}
						onChange={(e) => onCambiar({ incluirPrueba: e.target.checked })}
					/>
					Incluir cuentas de prueba
				</label>
			</div>
		</form>
	);
}
