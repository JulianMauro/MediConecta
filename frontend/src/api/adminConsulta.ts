import { api } from './client';
import { qs, type Pagina, type PagoAdmin } from './adminPagos';
import type { OrdenReparacion } from './adminFlota';

export interface ViajeAdmin {
	id: number;
	usuarioId: number;
	usuarioEmail: string;
	bicicletaId: number;
	bicicletaCodigo: string;
	origen: string;
	destino: string;
	plan: string;
	fechaInicio: string;
	fechaFin: string | null;
	duracionMinutos: number;
	enCurso: boolean;
	excedioTiempo: boolean;
	excesoCondonado: boolean;
}

export interface SuscripcionAdmin {
	id: number;
	usuarioId: number;
	usuarioEmail: string;
	plan: string;
	fechaInicio: string;
	fechaFin: string | null;
	estado: 'ACTIVA' | 'VENCIDA' | 'CANCELADA';
	vigente: boolean;
}

export interface ResultadoBusqueda {
	tipo: string;
	id: number;
	titulo: string;
	detalle: string;
	ruta: string;
}

export interface RegistroAuditoria {
	id: number;
	fecha: string;
	adminEmail: string | null;
	accion: string;
	entidad: string;
	entidadId: number | null;
	detalle: string;
	motivo: string | null;
}

export interface FichaUsuario {
	usuario: {
		id: number;
		nombre: string;
		apellido: string;
		email: string;
		dni: string | null;
		telefono: string | null;
		rol: string;
		activo: boolean;
		esPrueba: boolean;
		fechaCreacion: string;
	};
	planVigente: SuscripcionAdmin | null;
	bloqueo: { desde: string; motivo: string } | null;
	totales: { viajes: number; totalPagado: number; strikesActivos: number; ticketsAbiertos: number };
	suscripciones: SuscripcionAdmin[];
	strikes: { id: number; viajeId: number; estado: string; fecha: string; monto: number | null; pagoId: number | null }[];
	viajes: ViajeAdmin[];
	pagos: PagoAdmin[];
	tickets: { id: number; categoria: string; estado: string; fecha: string; motivo: string }[];
	auditoria: RegistroAuditoria[];
}

export interface FichaBicicleta {
	id: number;
	codigo: string;
	estado: string;
	ubicacion: string;
	ubicacionDesde: string | null;
	viajesTotales: number;
	viajes: ViajeAdmin[];
	ordenes: OrdenReparacion[];
	auditoria: RegistroAuditoria[];
}

export interface Sistema {
	ahora: string;
	zona: string;
	uptimeSegundos: number;
	java: string;
	baseDeDatos: { ok: boolean; producto?: string; latenciaMs?: number; error?: string };
	colaMensajes: { ok: boolean; latenciaMs?: number; error?: string };
	pasarelaPagos: { modo: 'MERCADO_PAGO' | 'SIMULADA'; webhooksConErrorUltimas24h: number };
	vencimientos: { ejecutada: boolean; ejecutadaEn?: string; vencidas?: number; avisosPrevios?: number };
	memoria: { usadaMb: number; maximaMb: number };
	contadores: Record<string, number>;
}

export interface CerrarViajeDirecto {
	anclajeDestinoId?: number;
	almacenId?: number;
	estadoBicicleta?: 'EN_REPARACION' | 'DESACTIVADA';
	condonarExceso: boolean;
	motivo: string;
}

export const adminConsultaApi = {
	viajes: (f: { enCurso?: string; excedio?: string; q?: string; desde?: string; hasta?: string; pagina?: number }) =>
		api.get<Pagina<ViajeAdmin>>(`/api/admin/datos/viajes${qs(f)}`),
	suscripciones: (f: { estado?: string; q?: string; pagina?: number }) =>
		api.get<Pagina<SuscripcionAdmin>>(`/api/admin/datos/suscripciones${qs(f)}`),
	buscar: (q: string) =>
		api.get<{ q: string; resultados: ResultadoBusqueda[] }>(`/api/admin/buscar${qs({ q })}`),
	fichaUsuario: (id: number) => api.get<FichaUsuario>(`/api/admin/fichas/usuarios/${id}`),
	fichaBicicleta: (id: number) => api.get<FichaBicicleta>(`/api/admin/fichas/bicicletas/${id}`),
	sistema: () => api.get<Sistema>('/api/admin/sistema'),
	auditoria: (f: { entidad?: string; accion?: string; q?: string; entidadId?: number; pagina?: number }) =>
		api.get<Pagina<RegistroAuditoria>>(`/api/admin/auditoria${qs({ ...f, tamano: 30 })}`),

	ejecutarVencimientos: () =>
		api.post<{ vencidas: number; avisosPrevios: number }>('/api/admin/suscripciones/vencimientos/ejecutar'),

	cerrarViaje: (id: number, req: CerrarViajeDirecto) =>
		api.post<{ resultado: string }>(`/api/admin/acciones/viajes/${id}/cerrar`, req),
	anularStrike: (id: number, motivo: string) =>
		api.post<{ resultado: string }>(`/api/admin/acciones/strikes/${id}/anular`, { motivo }),
	confirmarPago: (id: number, motivo: string, referencia?: string) =>
		api.post<{ resultado: string }>(`/api/admin/acciones/pagos/${id}/confirmar`, { motivo, referencia }),
	desbloquear: (usuarioId: number, motivo: string) =>
		api.post<{ resultado: string }>(`/api/admin/acciones/usuarios/${usuarioId}/desbloquear`, { motivo }),
};
