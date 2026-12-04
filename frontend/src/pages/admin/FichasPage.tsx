import { useState } from 'react';
import { Link, useNavigate, useParams, useSearchParams } from 'react-router-dom';
import { adminConsultaApi, type ResultadoBusqueda, type ViajeAdmin } from '../../api/adminConsulta';
import { useAuth } from '../../context/AuthContext';
import { Field } from '../../components/ui/Field';
import { Modal } from '../../components/ui/Modal';
import { tieneRol, nombreRol } from '../../lib/roles';
import { columnasAuditoria } from '../../components/admin/columnasAuditoria';
import { Estado, Tabla, fechaHora, mensajeDe, pesos, useCarga, type Columna } from '../../components/admin/comun';
import type { Rol } from '../../types/dto';

// ------------------------------------------------------------------ buscador

const ETIQUETA_TIPO: Record<string, string> = {
	USUARIO: 'Usuario',
	BICICLETA: 'Bicicleta',
	ESTACION: 'Estación',
	ALMACEN: 'Almacén',
	PLAN: 'Plan',
	CUPON: 'Cupón',
	PAGO: 'Pago',
	VIAJE: 'Viaje',
};

/** Resultado del buscador global del panel: usuarios, bicis, estaciones, almacenes, planes, cupones, pagos y viajes. */
export function BusquedaPage() {
	const [params] = useSearchParams();
	const q = params.get('q') ?? '';
	const { datos, cargando, error } = useCarga(() => adminConsultaApi.buscar(q), [q]);

	return (
		<section className="tarjeta">
			<div className="tarjeta-encabezado">
				<div>
					<h2>Resultados para “{q}”</h2>
					<p className="ayuda">Busca por nombre, email, DNI, código de bici, número de pago o viaje, estaciones, planes y cupones.</p>
				</div>
			</div>
			<Estado cargando={cargando} error={error} />
			{datos && datos.resultados.length === 0 && (
				<p className="ayuda">{q.trim().length < 2 ? 'Escribí al menos 2 letras.' : 'No encontré nada.'}</p>
			)}
			{datos && (
				<ul className="resultados-busqueda">
					{datos.resultados.map((r: ResultadoBusqueda) => (
						<li key={`${r.tipo}-${r.id}`} className="tarjeta">
							<span>
								<span className="pill">{ETIQUETA_TIPO[r.tipo] ?? r.tipo}</span> <strong>{r.titulo}</strong>
								<br />
								<span className="ayuda">{r.detalle}</span>
							</span>
							<Link to={r.ruta}>Abrir</Link>
						</li>
					))}
				</ul>
			)}
		</section>
	);
}

// ------------------------------------------------------------------ ficha de usuario

type Accion =
	| { tipo: 'desbloquear' }
	| { tipo: 'anular'; strikeId: number }
	| { tipo: 'confirmar'; pagoId: number };

/** Ficha 360 de un usuario: todo lo que se sabe de él, y las acciones directas que se le pueden hacer. */
export function FichaUsuarioPage() {
	const { id } = useParams();
	const { datos, cargando, error, recargar } = useCarga(() => adminConsultaApi.fichaUsuario(Number(id)), [id]);
	const { usuario: yo } = useAuth();
	const puedeActuar = yo ? tieneRol(yo.rol, 'ADMIN') : false;
	const [accion, setAccion] = useState<Accion | null>(null);
	const [aviso, setAviso] = useState<string | null>(null);

	if (cargando && !datos) return <p className="ayuda">Cargando…</p>;
	if (error || !datos) return <p className="error">{error ?? 'No se encontró el usuario.'}</p>;
	const u = datos.usuario;

	const colViajes = columnasViaje();

	return (
		<div className="ficha-360">
			<section className="tarjeta">
				<div className="tarjeta-encabezado">
					<div>
						<h2>
							{u.nombre} {u.apellido}{' '}
							<span className="pill">{nombreRol(u.rol as Rol)}</span>{' '}
							{!u.activo && <span className="pill pill-desactivada">Desactivado</span>}
							{u.esPrueba && <span className="pill">Prueba</span>}
						</h2>
						<p className="ayuda">
							{u.email} · DNI {u.dni ?? '—'} · Tel. {u.telefono ?? '—'} · Alta {fechaHora(u.fechaCreacion)}
						</p>
					</div>
					{puedeActuar && datos.bloqueo && (
						<button onClick={() => setAccion({ tipo: 'desbloquear' })}>Desbloquear cuenta</button>
					)}
				</div>
				{aviso && <p className="aviso aviso-ok">{aviso}</p>}
				{datos.bloqueo && (
					<p className="aviso aviso-alerta">
						Cuenta bloqueada desde {fechaHora(datos.bloqueo.desde)}: {datos.bloqueo.motivo}
					</p>
				)}
				<ul className="lista-simple">
					<li>
						Plan: <strong>{datos.planVigente ? `${datos.planVigente.plan} (hasta ${fechaHora(datos.planVigente.fechaFin)})` : 'sin plan vigente'}</strong>
					</li>
					<li>
						Viajes: <strong>{datos.totales.viajes}</strong> · Pagado en total: <strong>{pesos(datos.totales.totalPagado)}</strong> · Strikes activos:{' '}
						<strong>{datos.totales.strikesActivos}</strong> · Tickets abiertos: <strong>{datos.totales.ticketsAbiertos}</strong>
					</li>
				</ul>
			</section>

			<section className="tarjeta">
				<h3>Strikes</h3>
				<Tabla
					titulo="Strikes del usuario"
					filas={datos.strikes}
					clave={(s) => s.id}
					vacio="Sin strikes."
					columnas={[
						{ titulo: 'Strike', celda: (s) => `#${s.id}` },
						{ titulo: 'Viaje', celda: (s) => `#${s.viajeId}` },
						{ titulo: 'Fecha', celda: (s) => fechaHora(s.fecha) },
						{ titulo: 'Cobro', celda: (s) => (s.monto !== null ? pesos(s.monto) : '—') },
						{ titulo: 'Estado', celda: (s) => <span className="pill">{s.estado}</span> },
						{
							titulo: 'Acciones',
							celda: (s) =>
								puedeActuar && s.estado === 'ACTIVO' ? (
									<button className="boton-chico" onClick={() => setAccion({ tipo: 'anular', strikeId: s.id })}>
										Anular
									</button>
								) : null,
						},
					]}
				/>
			</section>

			<section className="tarjeta">
				<h3>Pagos</h3>
				<Tabla
					titulo="Últimos pagos"
					filas={datos.pagos}
					clave={(p) => p.id}
					vacio="Sin pagos."
					columnas={[
						{ titulo: 'Pago', celda: (p) => `#${p.id}` },
						{ titulo: 'Fecha', celda: (p) => fechaHora(p.fechaCreacion) },
						{ titulo: 'Concepto', celda: (p) => p.detalle },
						{ titulo: 'Monto', celda: (p) => pesos(p.monto) },
						{ titulo: 'Estado', celda: (p) => <span className="pill">{p.estado}</span> },
						{
							titulo: 'Acciones',
							celda: (p) =>
								puedeActuar && p.estado === 'PENDIENTE' ? (
									<button className="boton-chico" onClick={() => setAccion({ tipo: 'confirmar', pagoId: p.id })}>
										Confirmar a mano
									</button>
								) : null,
						},
					]}
				/>
			</section>

			<section className="tarjeta">
				<h3>Suscripciones</h3>
				<Tabla
					titulo="Suscripciones"
					filas={datos.suscripciones}
					clave={(s) => s.id}
					vacio="Nunca contrató un plan."
					columnas={[
						{ titulo: 'Plan', celda: (s) => s.plan },
						{ titulo: 'Desde', celda: (s) => fechaHora(s.fechaInicio) },
						{ titulo: 'Hasta', celda: (s) => fechaHora(s.fechaFin) },
						{ titulo: 'Estado', celda: (s) => <span className="pill">{s.vigente ? 'Vigente' : s.estado}</span> },
					]}
				/>
			</section>

			<section className="tarjeta">
				<h3>Últimos viajes</h3>
				<Tabla titulo="Últimos viajes" filas={datos.viajes} clave={(v) => v.id} columnas={colViajes} vacio="Todavía no viajó." />
			</section>

			<section className="tarjeta">
				<h3>Tickets</h3>
				<Tabla
					titulo="Tickets de soporte"
					filas={datos.tickets}
					clave={(t) => t.id}
					vacio="Sin tickets."
					columnas={[
						{ titulo: 'Ticket', celda: (t) => `#${t.id}` },
						{ titulo: 'Fecha', celda: (t) => fechaHora(t.fecha) },
						{ titulo: 'Categoría', celda: (t) => t.categoria },
						{ titulo: 'Estado', celda: (t) => <span className="pill">{t.estado}</span> },
						{ titulo: 'Motivo', celda: (t) => t.motivo },
					]}
				/>
			</section>

			<section className="tarjeta">
				<h3>Historial de acciones sobre este usuario</h3>
				<Tabla titulo="Auditoría" filas={datos.auditoria} clave={(r) => r.id} columnas={columnasAuditoria} vacio="Nadie hizo nada sobre esta cuenta desde el panel." />
			</section>

			{accion && (
				<AccionConMotivo
					accion={accion}
					usuarioId={u.id}
					onClose={() => setAccion(null)}
					onListo={(msg) => {
						setAccion(null);
						setAviso(msg);
						recargar();
					}}
				/>
			)}
		</div>
	);
}

function AccionConMotivo({
	accion,
	usuarioId,
	onClose,
	onListo,
}: {
	accion: Accion;
	usuarioId: number;
	onClose: () => void;
	onListo: (msg: string) => void;
}) {
	const [motivo, setMotivo] = useState('');
	const [referencia, setReferencia] = useState('');
	const [error, setError] = useState<string | null>(null);

	const titulo =
		accion.tipo === 'desbloquear'
			? 'Desbloquear la cuenta'
			: accion.tipo === 'anular'
				? `Anular el strike #${accion.strikeId}`
				: `Confirmar a mano el pago #${accion.pagoId}`;
	const descripcion =
		accion.tipo === 'desbloquear'
			? 'El cliente vuelve a poder sacar bicis. Si sigue con 3 strikes activos, el próximo exceso la bloquea de nuevo.'
			: accion.tipo === 'anular'
				? 'Se anula el strike y su cobro pendiente. Si con eso baja del umbral, la cuenta se desbloquea.'
				: 'Marca el pago como cobrado sin pasar por la pasarela (cobro en mano, comprobante...). Si es un plan, se activa.';

	async function ejecutar() {
		setError(null);
		try {
			const r =
				accion.tipo === 'desbloquear'
					? await adminConsultaApi.desbloquear(usuarioId, motivo)
					: accion.tipo === 'anular'
						? await adminConsultaApi.anularStrike(accion.strikeId, motivo)
						: await adminConsultaApi.confirmarPago(accion.pagoId, motivo, referencia || undefined);
			onListo(r.resultado);
		} catch (e) {
			setError(mensajeDe(e));
		}
	}

	return (
		<Modal
			title={titulo}
			description={`${descripcion} Queda en la auditoría y se le avisa al cliente.`}
			onClose={onClose}
			footer={
				<>
					<button className="boton-secundario" onClick={onClose}>
						Cancelar
					</button>
					<button disabled={!motivo.trim()} onClick={ejecutar}>
						Confirmar
					</button>
				</>
			}
		>
			{accion.tipo === 'confirmar' && (
				<Field label="Referencia" helpText="Opcional: número de comprobante o de operación.">
					<input value={referencia} maxLength={100} onChange={(e) => setReferencia(e.target.value)} />
				</Field>
			)}
			<Field label="Motivo" required>
				<input value={motivo} maxLength={300} onChange={(e) => setMotivo(e.target.value)} autoFocus />
			</Field>
			{error && <p className="error">{error}</p>}
		</Modal>
	);
}

function columnasViaje(): Columna<ViajeAdmin>[] {
	return [
		{ titulo: 'Viaje', celda: (v) => `#${v.id}` },
		{ titulo: 'Inicio', celda: (v) => fechaHora(v.fechaInicio) },
		{ titulo: 'Bici', celda: (v) => <Link to={`/admin/bicicletas/${v.bicicletaId}`}>{v.bicicletaCodigo}</Link> },
		{ titulo: 'Origen', celda: (v) => v.origen },
		{ titulo: 'Destino', celda: (v) => v.destino },
		{ titulo: 'Duración', celda: (v) => `${v.duracionMinutos} min${v.excedioTiempo ? ' ⚠' : ''}` },
		{
			titulo: 'Estado',
			celda: (v) => <span className="pill">{v.enCurso ? 'En curso' : 'Cerrado'}</span>,
		},
	];
}

// ------------------------------------------------------------------ ficha de bicicleta

export function FichaBicicletaPage() {
	const { id } = useParams();
	const navigate = useNavigate();
	const { datos, cargando, error } = useCarga(() => adminConsultaApi.fichaBicicleta(Number(id)), [id]);

	if (cargando && !datos) return <p className="ayuda">Cargando…</p>;
	if (error || !datos) {
		return (
			<>
				<p className="error">{error ?? 'No se encontró la bicicleta.'}</p>
				<button className="boton-secundario" onClick={() => navigate(-1)}>
					Volver
				</button>
			</>
		);
	}

	return (
		<div className="ficha-360">
			<section className="tarjeta">
				<h2>
					{datos.codigo} <span className={`pill pill-${datos.estado.toLowerCase()}`}>{datos.estado.replace('_', ' ')}</span>
				</h2>
				<p className="ayuda">
					{datos.ubicacion}
					{datos.ubicacionDesde && ` · desde ${fechaHora(datos.ubicacionDesde)}`} · {datos.viajesTotales} viajes en total
				</p>
			</section>
			<section className="tarjeta">
				<h3>Taller</h3>
				<Tabla
					titulo="Historial de reparaciones"
					filas={datos.ordenes}
					clave={(o) => o.id}
					vacio="Nunca pasó por el taller."
					columnas={[
						{ titulo: 'Orden', celda: (o) => `#${o.id}` },
						{ titulo: 'Tipo', celda: (o) => o.tipo },
						{ titulo: 'Motivo', celda: (o) => o.motivo },
						{ titulo: 'Abierta', celda: (o) => fechaHora(o.fechaApertura) },
						{ titulo: 'Cerrada', celda: (o) => fechaHora(o.fechaCierre) },
						{ titulo: 'Resolución', celda: (o) => o.resolucion ?? '—' },
						{ titulo: 'Costo', celda: (o) => pesos(o.costo) },
					]}
				/>
			</section>
			<section className="tarjeta">
				<h3>Últimos viajes</h3>
				<Tabla titulo="Últimos viajes con esta bici" filas={datos.viajes} clave={(v) => v.id} columnas={columnasViaje()} vacio="Todavía no se usó." />
			</section>
			<section className="tarjeta">
				<h3>Historial de acciones sobre esta bici</h3>
				<Tabla titulo="Auditoría" filas={datos.auditoria} clave={(r) => r.id} columnas={columnasAuditoria} vacio="Sin acciones registradas." />
			</section>
		</div>
	);
}
