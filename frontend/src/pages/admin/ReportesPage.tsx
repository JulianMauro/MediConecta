import '../../styles/reportes.css';
import '../../styles/reportes-areas.css';
import { Navigate, NavLink, useLocation, useParams } from 'react-router-dom';
import { AREAS, type Area } from '../../api/reportes';
import { AreaReporte } from '../../components/reportes/AreaReporte';
import { FiltroRango } from '../../components/reportes/FiltroRango';
import { AREAS_CFG } from '../../components/reportes/areas';
import { useFiltroReporte } from '../../hooks/useFiltroReporte';
import { useReporte } from '../../hooks/useReporte';

function esArea(valor: string | undefined): valor is Area {
	return AREAS.includes(valor as Area);
}

/** Reportes por área con filtro de rango compartido. Se carga con lazy() para no sumar Recharts al resto de la app. */
export default function ReportesPage() {
	const { area } = useParams();
	const location = useLocation();
	const { filtro, query, cambiar, aplicarPreset } = useFiltroReporte();

	if (!esArea(area)) {
		return <Navigate to={{ pathname: '/admin/reportes/operacion', search: location.search }} replace />;
	}
	const cfg = AREAS_CFG[area];

	return (
		<div className="reportes">
			<div className="inicio-encabezado">
				<h2>Reportes</h2>
			</div>

			<nav className="reportes-tabs" aria-label="Áreas de reportes">
				{AREAS.map((a) => (
					<NavLink key={a} to={{ pathname: `/admin/reportes/${a}`, search: location.search }}>
						{AREAS_CFG[a].titulo}
					</NavLink>
				))}
			</nav>

			<p className="texto-suave">{cfg.descripcion}</p>
			<FiltroRango filtro={filtro} onCambiar={cambiar} onPreset={aplicarPreset} />
			<ReporteCargado area={area} query={query} />
		</div>
	);
}

function ReporteCargado({ area, query }: { area: Area; query: string }) {
	const { datos, error, cargando } = useReporte(area, query);

	if (error) {
		return (
			<p className="aviso aviso-alerta" role="alert">
				{error}
			</p>
		);
	}
	if (cargando || !datos) {
		return (
			<p className="texto-suave" aria-busy="true">
				Cargando el reporte…
			</p>
		);
	}
	return <AreaReporte cfg={AREAS_CFG[area]} datos={datos} query={query} />;
}
