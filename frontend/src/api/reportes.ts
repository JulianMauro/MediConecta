import { api, descargarArchivo } from './client';
import type { ReporteDto, ResumenResponse } from '../types/dto';

export const AREAS = ['operacion', 'comercial', 'soporte', 'flota', 'usuarios'] as const;
export type Area = (typeof AREAS)[number];

export const reportesApi = {
	resumen: () => api.get<ResumenResponse>('/api/reportes/resumen'),
	/** query: los filtros ya armados (desde, hasta, agrupar, comparar, incluirPrueba). */
	reporte: (area: Area, query: string) => api.get<ReporteDto>(`/api/reportes/${area}?${query}`),
	csv: (area: Area, tabla: string, query: string) =>
		descargarArchivo(`/api/reportes/${area}/csv?${query}&tabla=${encodeURIComponent(tabla)}`),
};
