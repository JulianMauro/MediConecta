import { useState } from 'react';
import { adminConsultaApi, type RegistroAuditoria } from '../../api/adminConsulta';
import { Field } from '../ui/Field';
import { Estado, Tabla, exportarCsv, fechaHora, useCarga, type Columna } from './comun';
import { Paginador } from './PagosAdminSection';

const ENTIDADES = ['USUARIO', 'BICICLETA', 'VIAJE', 'PAGO', 'STRIKE', 'PLAN', 'CUPON', 'ALMACEN', 'ANCLAJE', 'ESTACION', 'WEBHOOK', 'SUSCRIPCION'];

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

/** Registro de auditoría: quién hizo qué desde el panel, sobre qué, cuándo y por qué. */
export function AuditoriaSection() {
	const [filtro, setFiltro] = useState({ q: '', entidad: '', accion: '' });
	const [aplicado, setAplicado] = useState(filtro);
	const [pagina, setPagina] = useState(0);
	const { datos, cargando, error } = useCarga(() => adminConsultaApi.auditoria({ ...aplicado, pagina }), [aplicado, pagina]);

	return (
		<section className="tarjeta">
			<div className="tarjeta-encabezado">
				<div>
					<h2>Auditoría</h2>
					<p className="ayuda">
						Todo lo que hace el personal desde el panel queda acá, con el motivo. Los registros no se pueden editar ni
						borrar.
					</p>
				</div>
			</div>
			<form
				className="filtros-admin"
				onSubmit={(e) => {
					e.preventDefault();
					setPagina(0);
					setAplicado(filtro);
				}}
			>
				<Field label="Buscar" helpText="En el detalle, el motivo o el email de quien lo hizo.">
					<input value={filtro.q} onChange={(e) => setFiltro({ ...filtro, q: e.target.value })} />
				</Field>
				<Field label="Sobre">
					<select value={filtro.entidad} onChange={(e) => setFiltro({ ...filtro, entidad: e.target.value })}>
						<option value="">Todo</option>
						{ENTIDADES.map((e) => (
							<option key={e}>{e}</option>
						))}
					</select>
				</Field>
				<Field label="Acción" helpText="Por ejemplo REEMBOLSAR_PAGO.">
					<input value={filtro.accion} onChange={(e) => setFiltro({ ...filtro, accion: e.target.value.toUpperCase() })} />
				</Field>
				<button type="submit">Filtrar</button>
			</form>
			{datos && (
				<div className="tarjeta-encabezado">
					<button className="boton-secundario" onClick={() => exportarCsv('auditoria.csv', columnasAuditoria, datos.content)}>
						Exportar esta página (CSV)
					</button>
				</div>
			)}
			<Estado cargando={cargando && !datos} error={error} />
			{datos && (
				<>
					<Tabla
						titulo={`${datos.totalElements} registros`}
						filas={datos.content}
						clave={(r) => r.id}
						columnas={columnasAuditoria}
						vacio="Todavía no hay registros."
					/>
					<Paginador pagina={datos.number} total={datos.totalPages} onCambio={setPagina} />
				</>
			)}
		</section>
	);
}
