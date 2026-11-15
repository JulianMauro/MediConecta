import { useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { adminConsultaApi, type SuscripcionAdmin, type ViajeAdmin } from '../../api/adminConsulta';
import { almacenesApi } from '../../api/almacenes';
import { estacionesApi } from '../../api/estaciones';
import { useAuth } from '../../context/AuthContext';
import { tieneRol } from '../../lib/roles';
import { Field } from '../ui/Field';
import { Modal } from '../ui/Modal';
import { Estado, Pestanas, Tabla, exportarCsv, fechaHora, mensajeDe, useCarga, type Columna } from './comun';
import { Paginador, TablaPagos } from './PagosAdminSection';

type Tab = 'viajes' | 'suscripciones' | 'pagos';

/** Tablas globales de todo lo que pasa en el sistema: viajes, suscripciones y pagos, con filtros y exportación. */
export function DatosSection() {
	const [params, setParams] = useSearchParams();
	const tab = (params.get('tab') as Tab) || 'viajes';
	const q = params.get('q') ?? '';

	return (
		<section className="tarjeta">
			<div className="tarjeta-encabezado">
				<div>
					<h2>Datos</h2>
					<p className="ayuda">Todos los viajes, suscripciones y pagos del sistema. Filtrá, buscá y exportá a CSV.</p>
				</div>
			</div>
			<Pestanas
				actual={tab}
				onCambio={(t) => setParams({ tab: t })}
				opciones={[
					{ id: 'viajes', etiqueta: 'Viajes' },
					{ id: 'suscripciones', etiqueta: 'Suscripciones' },
					{ id: 'pagos', etiqueta: 'Pagos' },
				]}
			/>
			{tab === 'viajes' && <Viajes qInicial={q} />}
			{tab === 'suscripciones' && <Suscripciones qInicial={q} />}
			{tab === 'pagos' && <TablaPagos />}
		</section>
	);
}

// ------------------------------------------------------------------ viajes

function Viajes({ qInicial }: { qInicial: string }) {
	const [filtro, setFiltro] = useState({ q: qInicial, estado: '', excedio: '', desde: '', hasta: '' });
	const [aplicado, setAplicado] = useState(filtro);
	const [pagina, setPagina] = useState(0);
	const { usuario } = useAuth();
	const puedeCerrar = usuario ? tieneRol(usuario.rol, 'ADMIN') : false;
	const { datos, cargando, error, recargar } = useCarga(
		() =>
			adminConsultaApi.viajes({
				q: aplicado.q,
				enCurso: aplicado.estado === 'abiertos' ? 'true' : aplicado.estado === 'cerrados' ? 'false' : undefined,
				excedio: aplicado.excedio,
				desde: aplicado.desde,
				hasta: aplicado.hasta,
				pagina,
			}),
		[aplicado, pagina],
	);
	const [cerrando, setCerrando] = useState<ViajeAdmin | null>(null);
	const [aviso, setAviso] = useState<string | null>(null);

	const columnas: Columna<ViajeAdmin>[] = [
		{ titulo: 'Viaje', celda: (v) => `#${v.id}`, csv: (v) => v.id },
		{ titulo: 'Inicio', celda: (v) => fechaHora(v.fechaInicio), csv: (v) => v.fechaInicio },
		{
			titulo: 'Cliente',
			celda: (v) => <Link to={`/admin/usuarios/${v.usuarioId}`}>{v.usuarioEmail}</Link>,
			csv: (v) => v.usuarioEmail,
		},
		{
			titulo: 'Bici',
			celda: (v) => <Link to={`/admin/bicicletas/${v.bicicletaId}`}>{v.bicicletaCodigo}</Link>,
			csv: (v) => v.bicicletaCodigo,
		},
		{ titulo: 'Origen', celda: (v) => v.origen, csv: (v) => v.origen },
		{ titulo: 'Destino', celda: (v) => v.destino, csv: (v) => v.destino },
		{ titulo: 'Plan', celda: (v) => v.plan, csv: (v) => v.plan },
		{
			titulo: 'Duración',
			celda: (v) => `${v.duracionMinutos} min${v.excedioTiempo ? ' ⚠' : ''}`,
			csv: (v) => v.duracionMinutos,
		},
		{
			titulo: 'Estado',
			celda: (v) => (
				<span className={`pill ${v.enCurso ? 'pill-en_viaje' : 'pill-disponible'}`}>
					{v.enCurso ? 'En curso' : v.excesoCondonado ? 'Cerrado (exceso perdonado)' : 'Cerrado'}
				</span>
			),
			csv: (v) => (v.enCurso ? 'EN_CURSO' : 'CERRADO'),
		},
		{
			titulo: 'Acciones',
			celda: (v) =>
				v.enCurso && puedeCerrar ? (
					<button className="boton-chico" onClick={() => setCerrando(v)}>
						Cerrar viaje
					</button>
				) : null,
		},
	];

	return (
		<div className="panel-vista">
			<form
				className="filtros-admin"
				onSubmit={(e) => {
					e.preventDefault();
					setPagina(0);
					setAplicado(filtro);
				}}
			>
				<Field label="Buscar" helpText="Email, código de bici o número de viaje.">
					<input value={filtro.q} onChange={(e) => setFiltro({ ...filtro, q: e.target.value })} />
				</Field>
				<Field label="Estado">
					<select value={filtro.estado} onChange={(e) => setFiltro({ ...filtro, estado: e.target.value })}>
						<option value="">Todos</option>
						<option value="abiertos">En curso</option>
						<option value="cerrados">Cerrados</option>
					</select>
				</Field>
				<Field label="Tiempo">
					<select value={filtro.excedio} onChange={(e) => setFiltro({ ...filtro, excedio: e.target.value })}>
						<option value="">Todos</option>
						<option value="true">Se pasaron del tiempo</option>
					</select>
				</Field>
				<Field label="Desde">
					<input type="date" value={filtro.desde} onChange={(e) => setFiltro({ ...filtro, desde: e.target.value })} />
				</Field>
				<Field label="Hasta">
					<input type="date" value={filtro.hasta} onChange={(e) => setFiltro({ ...filtro, hasta: e.target.value })} />
				</Field>
				<button type="submit">Filtrar</button>
			</form>
			{datos && (
				<div className="tarjeta-encabezado">
					<button className="boton-secundario" onClick={() => exportarCsv('viajes.csv', columnas, datos.content)}>
						Exportar esta página (CSV)
					</button>
				</div>
			)}
			{aviso && <p className="aviso aviso-ok">{aviso}</p>}
			<Estado cargando={cargando && !datos} error={error} />
			{datos && (
				<>
					<Tabla titulo={`${datos.totalElements} viajes`} filas={datos.content} clave={(v) => v.id} columnas={columnas} />
					<Paginador pagina={datos.number} total={datos.totalPages} onCambio={setPagina} />
				</>
			)}
			{cerrando && (
				<CerrarViaje
					viaje={cerrando}
					onClose={() => setCerrando(null)}
					onListo={(msg) => {
						setCerrando(null);
						setAviso(msg);
						recargar();
					}}
				/>
			)}
		</div>
	);
}

function CerrarViaje({ viaje, onClose, onListo }: { viaje: ViajeAdmin; onClose: () => void; onListo: (msg: string) => void }) {
	const estaciones = useCarga(() => estacionesApi.listar(), []);
	const almacenes = useCarga(() => almacenesApi.listar(), []);
	const [donde, setDonde] = useState<'anclaje' | 'almacen'>('anclaje');
	const [estacionId, setEstacionId] = useState<number | ''>('');
	const anclajes = useCarga(
		() => (estacionId === '' ? Promise.resolve([]) : estacionesApi.listarAnclajes(estacionId)),
		[estacionId],
	);
	const [anclajeId, setAnclajeId] = useState<number | ''>('');
	const [almacenId, setAlmacenId] = useState<number | ''>('');
	const [estadoBici, setEstadoBici] = useState<'EN_REPARACION' | 'DESACTIVADA'>('DESACTIVADA');
	const [condonar, setCondonar] = useState(false);
	const [motivo, setMotivo] = useState('');
	const [error, setError] = useState<string | null>(null);

	const listo = motivo.trim() && (donde === 'anclaje' ? anclajeId !== '' : almacenId !== '');

	async function cerrar() {
		setError(null);
		try {
			const r = await adminConsultaApi.cerrarViaje(viaje.id, {
				anclajeDestinoId: donde === 'anclaje' ? (anclajeId as number) : undefined,
				almacenId: donde === 'almacen' ? (almacenId as number) : undefined,
				estadoBicicleta: donde === 'almacen' ? estadoBici : undefined,
				condonarExceso: condonar,
				motivo,
			});
			onListo(r.resultado);
		} catch (e) {
			setError(mensajeDe(e, 'no se pudo cerrar el viaje'));
		}
	}

	return (
		<Modal
			title={`Cerrar el viaje #${viaje.id}`}
			description={`${viaje.usuarioEmail} lleva ${viaje.duracionMinutos} min con la bici ${viaje.bicicletaCodigo}. Se le avisa al cliente y queda en la auditoría.`}
			onClose={onClose}
			footer={
				<>
					<button className="boton-secundario" onClick={onClose}>
						Cancelar
					</button>
					<button disabled={!listo} onClick={cerrar}>
						Cerrar viaje
					</button>
				</>
			}
		>
			<Field label="La bici queda" required>
				<select value={donde} onChange={(e) => setDonde(e.target.value as 'anclaje' | 'almacen')}>
					<option value="anclaje">Anclada en una estación</option>
					<option value="almacen">En un almacén (se rompió o se perdió)</option>
				</select>
			</Field>
			{donde === 'anclaje' ? (
				<div className="formulario-2col">
					<Field label="Estación" required>
						<select
							value={estacionId}
							onChange={(e) => {
								setEstacionId(e.target.value ? Number(e.target.value) : '');
								setAnclajeId('');
							}}
						>
							<option value="">Elegí</option>
							{estaciones.datos?.map((e) => (
								<option key={e.id} value={e.id}>
									{e.nombre}
								</option>
							))}
						</select>
					</Field>
					<Field label="Dock libre" required>
						<select value={anclajeId} onChange={(e) => setAnclajeId(e.target.value ? Number(e.target.value) : '')}>
							<option value="">Elegí</option>
							{anclajes.datos
								?.filter((a) => a.estado === 'LIBRE')
								.map((a) => (
									<option key={a.id} value={a.id}>
										Dock {a.numero}
									</option>
								))}
						</select>
					</Field>
				</div>
			) : (
				<div className="formulario-2col">
					<Field label="Almacén" required>
						<select value={almacenId} onChange={(e) => setAlmacenId(e.target.value ? Number(e.target.value) : '')}>
							<option value="">Elegí</option>
							{almacenes.datos?.map((a) => (
								<option key={a.id} value={a.id}>
									{a.nombre}
								</option>
							))}
						</select>
					</Field>
					<Field label="Estado de la bici" required>
						<select value={estadoBici} onChange={(e) => setEstadoBici(e.target.value as 'EN_REPARACION' | 'DESACTIVADA')}>
							<option value="DESACTIVADA">Desactivada</option>
							<option value="EN_REPARACION">En reparación</option>
						</select>
					</Field>
				</div>
			)}
			<Field label="Tiempo extra" helpText="Si se pasó del tiempo, perdonar evita el strike y el cobro.">
				<label>
					<input type="checkbox" checked={condonar} onChange={(e) => setCondonar(e.target.checked)} /> Perdonar el exceso
				</label>
			</Field>
			<Field label="Motivo" required helpText="Queda en la auditoría y se le muestra al cliente.">
				<input value={motivo} maxLength={300} onChange={(e) => setMotivo(e.target.value)} />
			</Field>
			{error && <p className="error">{error}</p>}
		</Modal>
	);
}

// ------------------------------------------------------------------ suscripciones

function Suscripciones({ qInicial }: { qInicial: string }) {
	const [filtro, setFiltro] = useState({ q: qInicial, estado: '' });
	const [aplicado, setAplicado] = useState(filtro);
	const [pagina, setPagina] = useState(0);
	const { datos, cargando, error } = useCarga(
		() => adminConsultaApi.suscripciones({ ...aplicado, pagina }),
		[aplicado, pagina],
	);

	const columnas: Columna<SuscripcionAdmin>[] = [
		{ titulo: 'N°', celda: (s) => `#${s.id}`, csv: (s) => s.id },
		{
			titulo: 'Cliente',
			celda: (s) => <Link to={`/admin/usuarios/${s.usuarioId}`}>{s.usuarioEmail}</Link>,
			csv: (s) => s.usuarioEmail,
		},
		{ titulo: 'Plan', celda: (s) => s.plan, csv: (s) => s.plan },
		{ titulo: 'Desde', celda: (s) => fechaHora(s.fechaInicio), csv: (s) => s.fechaInicio },
		{ titulo: 'Hasta', celda: (s) => fechaHora(s.fechaFin), csv: (s) => s.fechaFin },
		{
			titulo: 'Estado',
			celda: (s) => (
				<span className={`pill ${s.vigente ? 'pill-disponible' : 'pill-desactivada'}`}>
					{s.vigente ? 'Vigente' : s.estado}
				</span>
			),
			csv: (s) => s.estado,
		},
	];

	return (
		<div className="panel-vista">
			<form
				className="filtros-admin"
				onSubmit={(e) => {
					e.preventDefault();
					setPagina(0);
					setAplicado(filtro);
				}}
			>
				<Field label="Buscar" helpText="Email del cliente o nombre del plan.">
					<input value={filtro.q} onChange={(e) => setFiltro({ ...filtro, q: e.target.value })} />
				</Field>
				<Field label="Estado">
					<select value={filtro.estado} onChange={(e) => setFiltro({ ...filtro, estado: e.target.value })}>
						<option value="">Todos</option>
						<option value="ACTIVA">Activa</option>
						<option value="VENCIDA">Vencida</option>
						<option value="CANCELADA">Cancelada</option>
					</select>
				</Field>
				<button type="submit">Filtrar</button>
			</form>
			{datos && (
				<div className="tarjeta-encabezado">
					<button className="boton-secundario" onClick={() => exportarCsv('suscripciones.csv', columnas, datos.content)}>
						Exportar esta página (CSV)
					</button>
				</div>
			)}
			<Estado cargando={cargando && !datos} error={error} />
			{datos && (
				<>
					<Tabla titulo={`${datos.totalElements} suscripciones`} filas={datos.content} clave={(s) => s.id} columnas={columnas} />
					<Paginador pagina={datos.number} total={datos.totalPages} onCambio={setPagina} />
				</>
			)}
		</div>
	);
}
