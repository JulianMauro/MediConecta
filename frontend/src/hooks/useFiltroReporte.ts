import { useCallback, useMemo } from 'react';
import { useSearchParams } from 'react-router-dom';
import { aTexto, rangoDePreset, sumarDias } from '../lib/fechas';
import type { Agrupacion } from '../types/dto';

export interface FiltroReporte {
	desde: string;
	hasta: string;
	/** '' = que el backend elija según el largo del rango. */
	agrupar: '' | Agrupacion;
	comparar: boolean;
	incluirPrueba: boolean;
}

/**
 * El filtro vive en la URL (?desde=&hasta=&agrupar=&comparar=1&prueba=1): un reporte filtrado se
 * puede compartir por link y sobrevive a recargar la página. Sin parámetros, los últimos 30 días.
 */
export function useFiltroReporte() {
	const [params, setParams] = useSearchParams();

	const filtro: FiltroReporte = useMemo(() => {
		const hoy = new Date();
		const agrupar = params.get('agrupar');
		return {
			desde: params.get('desde') ?? aTexto(sumarDias(hoy, -29)),
			hasta: params.get('hasta') ?? aTexto(hoy),
			agrupar: agrupar === 'HORA' || agrupar === 'DIA' || agrupar === 'SEMANA' || agrupar === 'MES' ? agrupar : '',
			comparar: params.get('comparar') === '1',
			incluirPrueba: params.get('prueba') === '1',
		};
	}, [params]);

	/** Query para el backend. */
	const query = useMemo(() => {
		const q = new URLSearchParams({ desde: filtro.desde, hasta: filtro.hasta });
		if (filtro.agrupar) q.set('agrupar', filtro.agrupar);
		if (filtro.comparar) q.set('comparar', 'true');
		if (filtro.incluirPrueba) q.set('incluirPrueba', 'true');
		return q.toString();
	}, [filtro]);

	const cambiar = useCallback(
		(cambio: Partial<FiltroReporte>) => {
			const siguiente = { ...filtro, ...cambio };
			const q = new URLSearchParams({ desde: siguiente.desde, hasta: siguiente.hasta });
			if (siguiente.agrupar) q.set('agrupar', siguiente.agrupar);
			if (siguiente.comparar) q.set('comparar', '1');
			if (siguiente.incluirPrueba) q.set('prueba', '1');
			setParams(q, { replace: true });
		},
		[filtro, setParams],
	);

	const aplicarPreset = useCallback(
		(preset: Parameters<typeof rangoDePreset>[0]) => cambiar(rangoDePreset(preset)),
		[cambiar],
	);

	return { filtro, query, cambiar, aplicarPreset };
}
