import { api } from './client';
import type {
	CheckoutResponse,
	PagoConfirmarRequest,
	PagoResponse,
	PasarelaResponse,
	SincronizacionPagoResponse,
} from '../types/dto';

export const pagosApi = {
	listarPropios: () => api.get<PagoResponse[]>('/api/pagos'),
	obtener: (id: number) => api.get<PagoResponse>(`/api/pagos/${id}`),
	confirmar: (id: number, req: PagoConfirmarRequest) => api.post<PagoResponse>(`/api/pagos/${id}/confirmar`, req),
	rechazar: (id: number) => api.post<PagoResponse>(`/api/pagos/${id}/rechazar`),
	pasarela: () => api.get<PasarelaResponse>('/api/pagos/pasarela'),
	checkout: (id: number) => api.post<CheckoutResponse>(`/api/pagos/${id}/checkout`),
	sincronizar: (id: number) => api.post<SincronizacionPagoResponse>(`/api/pagos/${id}/sincronizar`),
};
