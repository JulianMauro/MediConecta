import { Link } from 'react-router-dom';
import type { ReactNode } from 'react';
import type { IndicadorDto } from '../../types/dto';
import { formatearPorcentaje } from '../../lib/formato';

interface Props {
	titulo: string;
	/** Ya formateado: la tarjeta no sabe si es una cantidad, plata o minutos. */
	valor: ReactNode;
	detalle?: ReactNode;
	/** Variación contra el tramo anterior; sin él la tarjeta es solo un valor. */
	comparacion?: IndicadorDto;
	/** Contra qué se compara: "ayer" en el inicio, "período anterior" en los reportes. */
	contra?: string;
	/** Adónde lleva la tarjeta (la sección donde se resuelve). */
	to?: string;
	/** Resalta la tarjeta cuando hay algo para atender. */
	atencion?: boolean;
}

function Variacion({ ind, contra }: { ind: IndicadorDto; contra: string }) {
	if (ind.nuevo) {
		return <span className="indicador-variacion">nuevo ({contra}: 0)</span>;
	}
	if (ind.variacion === null) {
		return <span className="indicador-variacion">igual que {contra}</span>;
	}
	const sube = ind.variacion > 0;
	const baja = ind.variacion < 0;
	return (
		<span className="indicador-variacion">
			<span aria-hidden="true">{sube ? '▲' : baja ? '▼' : '='}</span> {formatearPorcentaje(Math.abs(ind.variacion))}
			<span className="sr-only">{sube ? ' más' : baja ? ' menos' : ' igual'} que {contra}</span>
			<span aria-hidden="true"> vs. {contra}</span>
		</span>
	);
}

export function TarjetaIndicador({ titulo, valor, detalle, comparacion, contra = 'ayer', to, atencion }: Props) {
	const cuerpo = (
		<>
			<span className="indicador-titulo">{titulo}</span>
			<span className="indicador-valor">{valor}</span>
			{comparacion && <Variacion ind={comparacion} contra={contra} />}
			{detalle && <span className="indicador-detalle">{detalle}</span>}
		</>
	);
	const clase = `indicador${atencion ? ' indicador-atencion' : ''}`;
	return to ? (
		<Link to={to} className={`${clase} indicador-link`}>
			{cuerpo}
		</Link>
	) : (
		<div className={clase}>{cuerpo}</div>
	);
}
