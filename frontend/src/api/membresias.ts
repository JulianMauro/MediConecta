import { api } from './client';
import type { MembresiaRequest, MembresiaResponse, SuscripcionRequest, SuscripcionResponse, PagoResponse } from '../types/dto';

export const membresiasApi = {
	listar: () => api.get<MembresiaResponse[]>('/api/membresias'),
	obtener: (id: number) => api.get<MembresiaResponse>(`/api/membresias/${id}`),
	crear: (req: MembresiaRequest) => api.post<MembresiaResponse>('/api/membresias', req),
	actualizar: (id: number, req: MembresiaRequest) => api.put<MembresiaResponse>(`/api/membresias/${id}`, req),
	desactivar: (id: number) => api.del<void>(`/api/membresias/${id}`),
	reactivar: (id: number) => api.post<void>(`/api/membresias/${id}/reactivar`),
	historialPrecios: (id: number) => api.get<HistorialPrecio[]>(`/api/membresias/${id}/historial-precios`),
};

export interface HistorialPrecio {
	id: number;
	fecha: string;
	precioAnterior: number | null;
	precioNuevo: number;
	tarifaAnterior: number | null;
	tarifaNueva: number;
	adminEmail: string | null;
}

export const suscripcionesApi = {
	listarPropias: () => api.get<SuscripcionResponse[]>('/api/suscripciones'),
	contratar: (req: SuscripcionRequest) => api.post<PagoResponse>('/api/suscripciones', req),
	cancelar: (id: number) => api.del<void>(`/api/suscripciones/${id}`),
};
