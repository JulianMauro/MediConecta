import { useCallback, useEffect, useState } from 'react';
import { reportesApi } from '../api/reportes';
import type { ResumenResponse } from '../types/dto';

const INTERVALO_MS = 30_000;

/**
 * El inicio del panel muestra "ahora", así que se vuelve a pedir cada 30 s, pero solo con la
 * pestaña visible: un admin que deja el panel abierto toda la noche haría 2.880 requests.
 * Al volver a la pestaña se refresca de inmediato.
 */
export function useResumen() {
	const [resumen, setResumen] = useState<ResumenResponse | null>(null);
	const [error, setError] = useState<string | null>(null);

	const consultar = useCallback(() => {
		return reportesApi
			.resumen()
			.then((r) => {
				setResumen(r);
				setError(null);
			})
			.catch(() => setError('No se pudo actualizar el resumen.'));
	}, []);

	useEffect(() => {
		consultar();
		const intervalo = setInterval(() => {
			if (document.visibilityState === 'visible') consultar();
		}, INTERVALO_MS);
		const alVolver = () => {
			if (document.visibilityState === 'visible') consultar();
		};
		document.addEventListener('visibilitychange', alVolver);
		return () => {
			clearInterval(intervalo);
			document.removeEventListener('visibilitychange', alVolver);
		};
	}, [consultar]);

	return { resumen, error, recargar: consultar };
}
