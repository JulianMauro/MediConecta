import type { Area } from '../../api/reportes';
import { formatearValor } from '../../lib/formato';
import { etiquetaPeriodo } from '../../lib/fechas';
import type { ReporteDto } from '../../types/dto';
import { BotonExportar } from './BotonExportar';
import { GraficoRanking } from './GraficoRanking';
import { GraficoSerie, type SerieNombrada } from './GraficoSerie';
import { MapaCalor } from './MapaCalor';
import { mapaCalorATabla } from './mapaCalorTabla';
import { Panel } from './Panel';
import { TablaRanking } from './TablaRanking';
import { TarjetaIndicador } from './TarjetaIndicador';
import { NOMBRES_SERIE, type AreaCfg, type PanelCfg } from './areas';

interface Props {
	cfg: AreaCfg;
	datos: ReporteDto;
	query: string;
}

/**
 * Una serie del backend se pide por su clave ("viajesPorPeriodo") o por un prefijo que junta
 * varias ("tickets" -> "tickets.PAGO", "tickets.ANCLAJE"...), las que se dibujan apiladas.
 */
function seriesDe(datos: ReporteDto, clave: string, titulo: string): SerieNombrada[] {
	if (datos.series[clave]) return [{ nombre: titulo, puntos: datos.series[clave] }];
	return Object.entries(datos.series)
		.filter(([k]) => k.startsWith(`${clave}.`))
		.map(([k, puntos]) => {
			const sufijo = k.slice(clave.length + 1);
			return { nombre: NOMBRES_SERIE[sufijo] ?? sufijo, puntos };
		});
}

function PanelSerie({ p, datos, area, query }: { p: Extract<PanelCfg, { tipo: 'serie' }>; datos: ReporteDto; area: Area; query: string }) {
	const series = seriesDe(datos, p.serie, p.titulo);
	const agrupar = datos.rango.agrupar;
	// el eje de "pendientes por día" es siempre diario aunque se agrupe por otra cosa
	const agrupacion = p.serie === 'pendientesPorDia' ? 'DIA' : agrupar;
	const hayDatos = series.some((s) => s.puntos.some((pt) => pt.valor !== 0));

	const periodos = series[0]?.puntos.map((pt) => pt.periodo) ?? [];
	const tabla = {
		columnas: ['Período', ...series.map((s) => s.nombre)],
		filas: periodos.map((per, i) => [
			etiquetaPeriodo(per, agrupacion),
			...series.map((s) => formatearValor(p.formato, s.puntos[i]?.valor ?? null)),
		]),
	};

	return (
		<Panel titulo={p.titulo} ayuda={p.ayuda} area={area} query={query} csv={`series.${p.serie}`} hayDatos={hayDatos} tabla={tabla}>
			<GraficoSerie series={series} modo={p.modo} formato={p.formato} agrupar={agrupacion} titulo={p.titulo} />
		</Panel>
	);
}

function PanelRanking({ p, datos, area, query }: { p: Extract<PanelCfg, { tipo: 'ranking' }>; datos: ReporteDto; area: Area; query: string }) {
	const filas = datos.rankings[p.ranking] ?? [];
	const hayDatos = filas.length > 0 && (p.modo === 'tabla' || filas.some((f) => f.valor !== 0));
	const tabla = {
		columnas: ['Nombre', p.columna ?? 'Valor'],
		filas: filas.map((f) => [f.etiqueta, formatearValor(p.formato, f.valor)]),
	};

	return (
		<Panel
			titulo={p.titulo}
			ayuda={p.ayuda}
			area={area}
			query={query}
			csv={`rankings.${p.ranking}`}
			hayDatos={hayDatos}
			tabla={p.modo === 'tabla' ? undefined : tabla}
		>
			{p.modo === 'tabla' ? (
				<TablaRanking filas={filas} formato={p.formato} columna={p.columna} />
			) : (
				<GraficoRanking filas={filas} modo={p.modo} formato={p.formato} titulo={p.titulo} />
			)}
		</Panel>
	);
}

/** Indicadores y paneles de un área, según su configuración (areas.ts). */
export function AreaReporte({ cfg, datos, query }: Props) {
	const comparado = datos.rango.comparado;

	return (
		<div className="area-reporte">
			<section aria-label="Indicadores">
				<div className="area-reporte-barra">
					<h3>Indicadores</h3>
					<BotonExportar area={cfg.area} tabla="indicadores" query={query} />
				</div>
				<div className="indicadores">
					{cfg.indicadores.map((i) => {
						const ind = datos.indicadores[i.clave];
						if (!ind) return null;
						return (
							<TarjetaIndicador
								key={i.clave}
								titulo={i.titulo}
								valor={formatearValor(i.formato, ind.valor)}
								detalle={i.detalle}
								comparacion={comparado && !i.puntual && ind.anterior !== null ? ind : undefined}
								contra="período anterior"
							/>
						);
					})}
				</div>
			</section>

			<div className="paneles-reporte">
				{cfg.paneles.map((p) => {
					if (p.tipo === 'serie') return <PanelSerie key={p.titulo} p={p} datos={datos} area={cfg.area} query={query} />;
					if (p.tipo === 'ranking') return <PanelRanking key={p.titulo} p={p} datos={datos} area={cfg.area} query={query} />;
					const celdas = datos.mapaCalor ?? [];
					return (
						<Panel
							key={p.titulo}
							titulo={p.titulo}
							ayuda={p.ayuda}
							area={cfg.area}
							query={query}
							hayDatos={celdas.flat().some((n) => n > 0)}
							tabla={mapaCalorATabla(celdas)}
						>
							<MapaCalor celdas={celdas} />
						</Panel>
					);
				})}
			</div>
		</div>
	);
}
