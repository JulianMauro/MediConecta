import { api } from './client';

export interface EstadoEstacion {
	estacionId: number;
	nombre: string;
	docksOperativos: number;
	docksLibres: number;
	bicisDisponibles: number;
	ocupacion: number;
	situacion: 'LLENA' | 'EQUILIBRADA' | 'VACIA';
}

export interface SugerenciaRebalanceo {
	origenEstacionId: number;
	origenNombre: string;
	destinoEstacionId: number;
	destinoNombre: string;
	cantidad: number;
	bicicletaIds: number[];
	bicicletaCodigos: string[];
	motivo: string;
}

export interface RebalanceoResponse {
	estaciones: EstadoEstacion[];
	sugerencias: SugerenciaRebalanceo[];
}

export interface BiciEnAlmacen {
	id: number;
	codigo: string;
	estado: 'DISPONIBLE' | 'EN_VIAJE' | 'DESACTIVADA' | 'EN_REPARACION';
	desde: string | null;
	dias: number | null;
}

export interface InventarioAlmacen {
	almacenId: number;
	nombre: string;
	capacidad: number;
	ocupadas: number;
	bicicletas: BiciEnAlmacen[];
}

export interface Inconsistencia {
	tipo: string;
	severidad: 'ALTA' | 'MEDIA';
	entidad: 'BICICLETA' | 'VIAJE' | 'ANCLAJE';
	entidadId: number;
	descripcion: string;
	accion: 'LIBERAR_ANCLAJE' | 'BICI_A_ALMACEN' | 'CERRAR_VIAJE' | null;
}

export type TipoOrden = 'CORRECTIVO' | 'PREVENTIVO';

export interface OrdenReparacion {
	id: number;
	bicicletaId: number;
	bicicletaCodigo: string;
	tipo: TipoOrden;
	estado: 'ABIERTA' | 'CERRADA';
	motivo: string;
	abiertaPor: string;
	fechaApertura: string;
	cerradaPor: string | null;
	fechaCierre: string | null;
	resolucion: string | null;
	costo: number | null;
}

export interface ServicePendiente {
	bicicletaId: number;
	codigo: string;
	estado: string;
	viajesDesdeUltimoService: number;
	umbral: number;
	ultimoService: string | null;
}

export const adminFlotaApi = {
	rebalanceo: () => api.get<RebalanceoResponse>('/api/admin/flota/rebalanceo'),
	aplicarRebalanceo: (origenEstacionId: number, destinoEstacionId: number, bicicletaIds: number[]) =>
		api.post<{ movimientoId: number }>('/api/admin/flota/rebalanceo/aplicar', {
			origenEstacionId,
			destinoEstacionId,
			bicicletaIds,
		}),
	inventario: () => api.get<InventarioAlmacen[]>('/api/admin/flota/inventario'),
	inconsistencias: () => api.get<Inconsistencia[]>('/api/admin/flota/inconsistencias'),
	liberarAnclaje: (id: number) => api.post<void>(`/api/admin/flota/inconsistencias/anclajes/${id}/liberar`),
	biciAAlmacen: (id: number, almacenId: number) =>
		api.post<void>(`/api/admin/flota/inconsistencias/bicicletas/${id}/a-almacen`, { almacenId }),

	ordenes: (estado?: 'ABIERTA' | 'CERRADA') =>
		api.get<OrdenReparacion[]>(`/api/admin/mantenimiento/ordenes${estado ? `?estado=${estado}` : ''}`),
	abrirOrden: (req: { bicicletaId: number; almacenId?: number; tipo: TipoOrden; motivo: string }) =>
		api.post<OrdenReparacion>('/api/admin/mantenimiento/ordenes', req),
	cerrarOrden: (id: number, req: { resolucion: string; costo?: number }) =>
		api.post<OrdenReparacion>(`/api/admin/mantenimiento/ordenes/${id}/cerrar`, req),
	historialBici: (id: number) => api.get<OrdenReparacion[]>(`/api/admin/mantenimiento/bicicletas/${id}/historial`),
	serviceVencidos: () => api.get<ServicePendiente[]>('/api/admin/mantenimiento/service-vencidos'),
};
