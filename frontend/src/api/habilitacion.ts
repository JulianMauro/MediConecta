import { api } from './client';
import type { EstacionResponse, EstacionUpdateRequest } from '../types/dto';

/** Lo que la API agrega a una estación: su habilitación municipal y su número de versión. */
export interface EstacionGestion extends EstacionResponse {
	habilitacionExpediente: string | null;
	habilitacionVence: string | null;
	version: number;
}

/** Guarda solo si nadie modificó la estación desde que se leyó: si no, la API responde 412. */
export function actualizarEstacion(estacion: { id: number; version: number }, req: EstacionUpdateRequest) {
	return api.put<EstacionGestion>(`/api/estaciones/${estacion.id}`, req, {
		headers: { 'If-Match': `"${estacion.version}"` },
	});
}

/** Consulta al registro municipal si el lugar está habilitado. */
export function verificarHabilitacion(id: number) {
	return api.post<EstacionGestion>(`/api/estaciones/${id}/habilitacion`);
}
