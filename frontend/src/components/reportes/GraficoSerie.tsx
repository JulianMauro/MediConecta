import {
	Area,
	AreaChart,
	Bar,
	BarChart,
	CartesianGrid,
	Legend,
	Line,
	LineChart,
	ResponsiveContainer,
	Tooltip,
	XAxis,
	YAxis,
} from 'recharts';
import { etiquetaPeriodo } from '../../lib/fechas';
import { formatearValor, type Formato } from '../../lib/formato';
import type { Agrupacion, PuntoSerieDto } from '../../types/dto';

export interface SerieNombrada {
	nombre: string;
	puntos: PuntoSerieDto[];
}

interface Props {
	series: SerieNombrada[];
	modo: 'linea' | 'area' | 'barras' | 'apilado';
	formato: Formato;
	agrupar: Agrupacion;
	titulo: string;
}

/** Colores categóricos de styles/reportes.css: cambian solos con el modo claro y oscuro. */
const COLORES = ['var(--serie-1)', 'var(--serie-2)', 'var(--serie-3)', 'var(--serie-4)', 'var(--serie-5)', 'var(--serie-6)'];

const TICK = { fill: 'var(--texto-suave)', fontSize: 11 };

/**
 * Gráfico de una o varias series sobre los mismos períodos. Todas traen los mismos baldes (el
 * backend rellena con 0), salvo las "usuarios en viaje" que solo tienen los baldes con foto.
 */
export function GraficoSerie({ series, modo, formato, agrupar, titulo }: Props) {
	const periodos = [...new Set(series.flatMap((s) => s.puntos.map((p) => p.periodo)))].sort();
	const datos = periodos.map((periodo) => {
		const fila: Record<string, string | number | null> = { periodo };
		for (const s of series) {
			fila[s.nombre] = s.puntos.find((p) => p.periodo === periodo)?.valor ?? null;
		}
		return fila;
	});

	const ejes = (
		<>
			<CartesianGrid stroke="var(--borde)" strokeDasharray="3 3" vertical={false} />
			<XAxis
				dataKey="periodo"
				tick={TICK}
				stroke="var(--borde-fuerte)"
				tickFormatter={(p: string) => etiquetaPeriodo(p, agrupar)}
				minTickGap={24}
			/>
			<YAxis tick={TICK} stroke="var(--borde-fuerte)" width={56} tickFormatter={(v: number) => formatearValor(formato, v)} />
			<Tooltip
				contentStyle={{ background: 'var(--superficie)', border: '1px solid var(--borde)', borderRadius: 8 }}
				labelStyle={{ color: 'var(--texto)' }}
				itemStyle={{ color: 'var(--texto)' }}
				labelFormatter={(p) => etiquetaPeriodo(String(p), agrupar)}
				formatter={(v) => formatearValor(formato, typeof v === 'number' ? v : null)}
			/>
			{series.length > 1 && <Legend wrapperStyle={{ color: 'var(--texto)', fontSize: 12 }} />}
		</>
	);

	const margen = { top: 8, right: 12, left: 0, bottom: 0 };
	let grafico;
	if (modo === 'barras' || modo === 'apilado') {
		grafico = (
			<BarChart data={datos} margin={margen}>
				{ejes}
				{series.map((s, i) => (
					<Bar key={s.nombre} dataKey={s.nombre} fill={COLORES[i % COLORES.length]} stackId={modo === 'apilado' ? 'a' : undefined} />
				))}
			</BarChart>
		);
	} else if (modo === 'area') {
		grafico = (
			<AreaChart data={datos} margin={margen}>
				{ejes}
				{series.map((s, i) => (
					<Area
						key={s.nombre}
						dataKey={s.nombre}
						type="monotone"
						stroke={COLORES[i % COLORES.length]}
						fill={COLORES[i % COLORES.length]}
						fillOpacity={0.2}
						connectNulls
					/>
				))}
			</AreaChart>
		);
	} else {
		grafico = (
			<LineChart data={datos} margin={margen}>
				{ejes}
				{series.map((s, i) => (
					<Line
						key={s.nombre}
						dataKey={s.nombre}
						type="monotone"
						stroke={COLORES[i % COLORES.length]}
						strokeWidth={2}
						dot={datos.length <= 31}
						connectNulls
					/>
				))}
			</LineChart>
		);
	}

	return (
		<div className="grafico-reporte" role="img" aria-label={`${titulo}: gráfico por período. Hay una vista como tabla.`}>
			<ResponsiveContainer width="100%" height={260}>
				{grafico}
			</ResponsiveContainer>
		</div>
	);
}
