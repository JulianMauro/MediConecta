import { api } from './client';
import type { BicicletaEstadoRequest, BicicletaRequest, BicicletaResponse } from '../types/dto';

export const bicicletasApi = {
	listar: () => api.get<BicicletaResponse[]>('/api/bicicletas'),
	obtener: (id: number) => api.get<BicicletaResponse>(`/api/bicicletas/${id}`),
	crear: (req: BicicletaRequest) => api.post<BicicletaResponse>('/api/bicicletas', req),
	renombrar: (id: number, codigo: string) => api.put<BicicletaResponse>(`/api/bicicletas/${id}`, { codigo }),
	eliminar: (id: number) => api.del<void>(`/api/bicicletas/${id}`),
	cambiarEstado: (id: number, req: BicicletaEstadoRequest) =>
		api.patch<BicicletaResponse>(`/api/bicicletas/${id}/estado`, req),
};
