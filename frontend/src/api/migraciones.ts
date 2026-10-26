import { api } from './client';
import type { MigracionResponse, ReporteMigracion, ResultadoMigracion } from '../types/dto';

function formulario(archivo: File): FormData {
	const datos = new FormData();
	datos.append('archivo', archivo);
	return datos;
}

/** Solo SUPERADMIN: el backend devuelve 403 a cualquier otro rol, ADMIN incluido. */
export const migracionesApi = {
	/** Dry-run: no escribe nada. Responde el reporte aunque el archivo tenga errores. */
	validar: (archivo: File) => api.post<ReporteMigracion>('/api/migraciones/validar', formulario(archivo)),
	/** Si el archivo tiene errores falla con 422 y el reporte en ApiError.datos. */
	ejecutar: (archivo: File) => api.post<ResultadoMigracion>('/api/migraciones', formulario(archivo)),
	historial: () => api.get<MigracionResponse[]>('/api/migraciones'),
	plantilla: () => api.get<unknown>('/api/migraciones/plantilla'),
};
