import { Bar, BarChart, Cell, Legend, Pie, PieChart, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import { formatearValor, type Formato } from '../../lib/formato';
import type { FilaRankingDto } from '../../types/dto';

interface Props {
	filas: FilaRankingDto[];
	modo: 'barras' | 'divergente' | 'torta';
	formato: Formato;
	titulo: string;
}

const COLORES = ['var(--serie-1)', 'var(--serie-2)', 'var(--serie-3)', 'var(--serie-4)', 'var(--serie-5)', 'var(--serie-6)'];
const TICK = { fill: 'var(--texto-suave)', fontSize: 11 };
const TOOLTIP = {
	contentStyle: { background: 'var(--superficie)', border: '1px solid var(--borde)', borderRadius: 8 },
	labelStyle: { color: 'var(--texto)' },
	itemStyle: { color: 'var(--texto)' },
};

/** Cada fila tiene que leerse completa: el eje de etiquetas se ensancha según el texto más largo. */
function anchoEtiquetas(filas: FilaRankingDto[]): number {
	const largo = Math.max(...filas.map((f) => f.etiqueta.length));
	return Math.min(220, Math.max(80, largo * 6.5));
}

/** Ranking como barras horizontales, barras divergentes (negativo/positivo) o torta. */
export function GraficoRanking({ filas, modo, formato, titulo }: Props) {
	const datos = filas.map((f) => ({ etiqueta: f.etiqueta, valor: f.valor ?? 0 }));
	const etiqueta = `${titulo}: gráfico. Hay una vista como tabla.`;

	if (modo === 'torta') {
		return (
			<div className="grafico-reporte" role="img" aria-label={etiqueta}>
				<ResponsiveContainer width="100%" height={260}>
					<PieChart>
						<Pie data={datos.filter((d) => d.valor > 0)} dataKey="valor" nameKey="etiqueta" innerRadius={50} outerRadius={90} stroke="var(--superficie)">
							{datos
								.filter((d) => d.valor > 0)
								.map((d, i) => (
									<Cell key={d.etiqueta} fill={COLORES[i % COLORES.length]} />
								))}
						</Pie>
						<Tooltip {...TOOLTIP} formatter={(v) => formatearValor(formato, typeof v === 'number' ? v : null)} />
						<Legend wrapperStyle={{ color: 'var(--texto)', fontSize: 12 }} />
					</PieChart>
				</ResponsiveContainer>
			</div>
		);
	}

	const alto = Math.max(160, datos.length * 34 + 40);
	return (
		<div className="grafico-reporte" role="img" aria-label={etiqueta}>
			<ResponsiveContainer width="100%" height={alto}>
				<BarChart data={datos} layout="vertical" margin={{ top: 4, right: 24, left: 0, bottom: 0 }}>
					<XAxis type="number" tick={TICK} stroke="var(--borde-fuerte)" tickFormatter={(v: number) => formatearValor(formato, v)} />
					<YAxis type="category" dataKey="etiqueta" tick={TICK} stroke="var(--borde-fuerte)" width={anchoEtiquetas(filas)} interval={0} />
					<Tooltip {...TOOLTIP} cursor={{ fill: 'var(--superficie-hover)' }} formatter={(v) => formatearValor(formato, typeof v === 'number' ? v : null)} />
					<Bar dataKey="valor" radius={[0, 4, 4, 0]}>
						{datos.map((d) => (
							<Cell key={d.etiqueta} fill={modo === 'divergente' && d.valor < 0 ? 'var(--serie-3)' : 'var(--serie-1)'} />
						))}
					</Bar>
				</BarChart>
			</ResponsiveContainer>
		</div>
	);
}
