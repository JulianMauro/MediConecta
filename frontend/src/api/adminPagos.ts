import { api } from './client';

export interface Pagina<T> {
	content: T[];
	totalElements: number;
	totalPages: number;
	number: number;
	size: number;
}

export type EstadoPagoAdmin = 'PENDIENTE' | 'PAGADO' | 'RECHAZADO' | 'ANULADO' | 'REEMBOLSADO';

export interface PagoAdmin {
	id: number;
	usuarioId: number;
	usuarioEmail: string;
	concepto: 'MEMBRESIA' | 'TIEMPO_EXTRA';
	detalle: string;
	monto: number;
	estado: EstadoPagoAdmin;
	fechaCreacion: string;
	fechaResolucion: string | null;
	referenciaPasarela: string | null;
	fechaReembolso: string | null;
	motivoReembolso: string | null;
}

export interface FilaConciliacion {
	pagoId: number;
	usuarioEmail: string;
	estado: EstadoPagoAdmin;
	montoRegistrado: number;
	montoPasarela: number | null;
	estadoPasarela: string | null;
	resultado: string;
	detalle: string;
}

export interface Conciliacion {
	modo: 'MERCADO_PAGO' | 'SIMULADA';
	desde: string;
	hasta: string;
	revisados: number;
	conDiferencias: number;
	totalRegistrado: number;
	totalPasarela: number | null;
	sinRevisar: number;
	filas: FilaConciliacion[];
}

export type ResultadoWebhook = 'RECIBIDO' | 'PROCESADO' | 'IGNORADO' | 'FIRMA_INVALIDA' | 'ERROR';

export interface Webhook {
	id: number;
	fechaRecepcion: string;
	tipo: string | null;
	paymentId: string | null;
	requestId: string | null;
	resultado: ResultadoWebhook;
	detalle: string | null;
	fechaResolucion: string | null;
	reintentos: number;
}

export interface FiltroPagos {
	estado?: string;
	concepto?: string;
	q?: string;
	desde?: string;
	hasta?: string;
	pagina?: number;
}

/** Arma un query string salteando lo vacío. */
export function qs(params: Record<string, string | number | undefined | null>): string {
	const p = Object.entries(params)
		.filter(([, v]) => v !== undefined && v !== null && v !== '')
		.map(([k, v]) => `${k}=${encodeURIComponent(String(v))}`);
	return p.length ? `?${p.join('&')}` : '';
}

export const adminPagosApi = {
	listar: (f: FiltroPagos) => api.get<Pagina<PagoAdmin>>(`/api/admin/pagos${qs({ ...f, tamano: 25 })}`),
	reembolsar: (id: number, motivo: string) => api.post<PagoAdmin>(`/api/admin/pagos/${id}/reembolsar`, { motivo }),
	reintentar: (id: number) =>
		api.post<{ pagoId: number; estado: EstadoPagoAdmin; estadoPasarela: string | null; detallePasarela: string | null }>(
			`/api/admin/pagos/${id}/reintentar`,
		),
	reintentarPendientes: () =>
		api.post<{ revisados: number; confirmados: number; fallidos: number }>('/api/admin/pagos/reintentar-pendientes'),
	conciliacion: (desde?: string, hasta?: string) =>
		api.get<Conciliacion>(`/api/admin/pagos/conciliacion${qs({ desde, hasta })}`),
	webhooks: (resultado?: string, pagina = 0) =>
		api.get<Pagina<Webhook>>(`/api/admin/pagos/webhooks${qs({ resultado, pagina, tamano: 25 })}`),
	reprocesarWebhook: (id: number) => api.post<Webhook>(`/api/admin/pagos/webhooks/${id}/reprocesar`),
};
