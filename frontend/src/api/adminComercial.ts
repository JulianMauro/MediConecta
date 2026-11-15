import { api } from './client';

export type TipoCupon = 'PORCENTAJE' | 'MONTO_FIJO';

export interface Cupon {
	id: number;
	codigo: string;
	descripcion: string | null;
	tipo: TipoCupon;
	valor: number;
	membresiaId: number | null;
	membresiaNombre: string | null;
	vigenteDesde: string | null;
	vigenteHasta: string | null;
	usosMaximos: number | null;
	usos: number;
	activo: boolean;
	utilizable: boolean;
}

export interface CuponRequest {
	codigo: string;
	descripcion?: string;
	tipo: TipoCupon;
	valor: number;
	membresiaId?: number | null;
	vigenteDesde?: string;
	vigenteHasta?: string;
	usosMaximos?: number | null;
}

export interface PrevisualizacionCupon {
	codigo: string;
	descripcion: string | null;
	precioOriginal: number;
	descuento: number;
	precioFinal: number;
}

export const cuponesApi = {
	listar: () => api.get<Cupon[]>('/api/admin/cupones'),
	crear: (req: CuponRequest) => api.post<Cupon>('/api/admin/cupones', req),
	actualizar: (id: number, req: CuponRequest) => api.put<Cupon>(`/api/admin/cupones/${id}`, req),
	activar: (id: number) => api.post<void>(`/api/admin/cupones/${id}/activar`),
	desactivar: (id: number) => api.post<void>(`/api/admin/cupones/${id}/desactivar`),
	validar: (codigo: string, membresiaId: number) =>
		api.get<PrevisualizacionCupon>(
			`/api/cupones/validar?codigo=${encodeURIComponent(codigo)}&membresiaId=${membresiaId}`,
		),
};
