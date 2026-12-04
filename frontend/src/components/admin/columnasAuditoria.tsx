import type { RegistroAuditoria } from '../../api/adminConsulta';
import { fechaHora, type Columna } from './comun';

/**
 * Columnas de la tabla de auditoria. Viven aparte del componente porque las usan dos
 * pantallas (AuditoriaSection y las fichas 360) y porque un .tsx que exporta algo que
 * no es un componente rompe el Fast Refresh de Vite.
 */
export const columnasAuditoria: Columna<RegistroAuditoria>[] = [
	{ titulo: 'Cuándo', celda: (r) => fechaHora(r.fecha), csv: (r) => r.fecha },
	{ titulo: 'Quién', celda: (r) => r.adminEmail ?? '—', csv: (r) => r.adminEmail },
	{ titulo: 'Acción', celda: (r) => <span className="pill">{r.accion.replace(/_/g, ' ')}</span>, csv: (r) => r.accion },
	{
		titulo: 'Sobre',
		celda: (r) => (r.entidadId ? `${r.entidad} #${r.entidadId}` : r.entidad),
		csv: (r) => `${r.entidad} ${r.entidadId ?? ''}`,
	},
	{ titulo: 'Qué pasó', celda: (r) => r.detalle, csv: (r) => r.detalle },
	{ titulo: 'Motivo', celda: (r) => r.motivo ?? '—', csv: (r) => r.motivo },
];
