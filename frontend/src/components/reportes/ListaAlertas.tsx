import { Link } from 'react-router-dom';
import type { AlertaDto } from '../../types/dto';

const ETIQUETA: Record<AlertaDto['gravedad'], string> = { ALTA: 'Urgente', MEDIA: 'Atender', BAJA: 'Aviso' };

export function ListaAlertas({ alertas }: { alertas: AlertaDto[] }) {
	if (alertas.length === 0) {
		return <p className="aviso aviso-ok">Todo en orden: no hay nada que requiera atención ahora.</p>;
	}
	return (
		<ul className="alertas">
			{alertas.map((a) => (
				<li key={a.tipo} className={`alerta alerta-${a.gravedad.toLowerCase()}`}>
					<span className="alerta-gravedad">{ETIQUETA[a.gravedad]}</span>
					<div className="alerta-cuerpo">
						<strong>{a.titulo}</strong>
						<span>{a.detalle}</span>
					</div>
					{a.ruta && (
						<Link to={a.ruta} className="alerta-ir">
							Ver
						</Link>
					)}
				</li>
			))}
		</ul>
	);
}
