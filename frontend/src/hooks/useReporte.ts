import { useEffect, useState } from 'react';
import { reportesApi, type Area } from '../api/reportes';
import type { ReporteDto } from '../types/dto';

interface Resultado {
	clave: string;
	datos: ReporteDto | null;
	error: string | null;
}

/**
 * Pide un reporte cada vez que cambia el área o el filtro. Los reportes son históricos y no
 * cambian mientras se miran: no hay polling. Una respuesta vieja (de un filtro anterior) se
 * descarta, así que cargando = "el resultado guardado no es del filtro actual".
 */
export function useReporte(area: Area, query: string) {
	const clave = `${area}?${query}`;
	const [resultado, setResultado] = useState<Resultado | null>(null);

	useEffect(() => {
		let cancelado = false;
		reportesApi
			.reporte(area, query)
			.then((datos) => !cancelado && setResultado({ clave, datos, error: null }))
			.catch((e: unknown) => {
				if (!cancelado) {
					setResultado({ clave, datos: null, error: e instanceof Error ? e.message : 'No se pudo cargar el reporte.' });
				}
			});
		return () => {
			cancelado = true;
		};
	}, [area, query, clave]);

	const vigente = resultado?.clave === clave ? resultado : null;
	return { datos: vigente?.datos ?? null, error: vigente?.error ?? null, cargando: vigente === null };
}
