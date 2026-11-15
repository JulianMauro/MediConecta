import { useState } from 'react';
import { adminFlotaApi, type Inconsistencia, type OrdenReparacion, type TipoOrden } from '../../api/adminFlota';
import { almacenesApi } from '../../api/almacenes';
import { bicicletasApi } from '../../api/bicicletas';
import { Field } from '../ui/Field';
import { Modal } from '../ui/Modal';
import { Estado, Pestanas, Tabla, fechaHora, mensajeDe, pesos, useCarga, type Columna } from './comun';

type Vista = 'rebalanceo' | 'inventario' | 'inconsistencias' | 'taller';

/** Operación de la flota: lo que el admin mira y toca todos los días para que haya bicis donde hacen falta. */
export function OperacionFlota() {
	const [vista, setVista] = useState<Vista>('rebalanceo');
	const incons = useCarga(() => adminFlotaApi.inconsistencias(), []);
	const pendientes = incons.datos?.length ?? 0;

	return (
		<section className="tarjeta">
			<div className="tarjeta-encabezado">
				<div>
					<h2>Operación de flota</h2>
					<p className="ayuda">Equilibrar estaciones, taller, inventario por almacén y datos que no cuadran.</p>
				</div>
			</div>
			<Pestanas
				actual={vista}
				onCambio={setVista}
				opciones={[
					{ id: 'rebalanceo', etiqueta: 'Rebalanceo' },
					{ id: 'inventario', etiqueta: 'Almacenes' },
					{ id: 'inconsistencias', etiqueta: 'Inconsistencias', contador: pendientes },
					{ id: 'taller', etiqueta: 'Taller' },
				]}
			/>
			{vista === 'rebalanceo' && <Rebalanceo />}
			{vista === 'inventario' && <Inventario />}
			{vista === 'inconsistencias' && <Inconsistencias carga={incons} />}
			{vista === 'taller' && <Taller />}
		</section>
	);
}

// ------------------------------------------------------------------ rebalanceo

function Rebalanceo() {
	const { datos, cargando, error, recargar } = useCarga(() => adminFlotaApi.rebalanceo(), []);
	const [aplicando, setAplicando] = useState<number | null>(null);
	const [aviso, setAviso] = useState<string | null>(null);
	const [fallo, setFallo] = useState<string | null>(null);

	async function aplicar(i: number) {
		const s = datos!.sugerencias[i];
		setAplicando(i);
		setFallo(null);
		try {
			const r = await adminFlotaApi.aplicarRebalanceo(s.origenEstacionId, s.destinoEstacionId, s.bicicletaIds);
			setAviso(`Movimiento #${r.movimientoId} registrado: ${s.cantidad} bici(s) de ${s.origenNombre} a ${s.destinoNombre}.`);
			await recargar();
		} catch (e) {
			setFallo(mensajeDe(e, 'no se pudo armar el movimiento'));
		} finally {
			setAplicando(null);
		}
	}

	return (
		<div className="panel-vista">
			<Estado cargando={cargando && !datos} error={error} />
			{aviso && <p className="aviso aviso-ok">{aviso}</p>}
			{fallo && <p className="error">{fallo}</p>}
			{datos && (
				<>
					<h3>Cómo está cada estación</h3>
					<Tabla
						titulo="Ocupación de las estaciones"
						filas={datos.estaciones}
						clave={(e) => e.estacionId}
						columnas={[
							{ titulo: 'Estación', celda: (e) => e.nombre },
							{ titulo: 'Bicis disponibles', celda: (e) => `${e.bicisDisponibles} de ${e.docksOperativos} docks` },
							{ titulo: 'Docks libres', celda: (e) => e.docksLibres },
							{ titulo: 'Ocupación', celda: (e) => `${Math.round(e.ocupacion * 100)} %` },
							{
								titulo: 'Situación',
								celda: (e) => (
									<span className={`pill ${e.situacion === 'EQUILIBRADA' ? 'pill-disponible' : 'pill-en_reparacion'}`}>
										{e.situacion === 'LLENA' ? 'Llena' : e.situacion === 'VACIA' ? 'Casi vacía' : 'Equilibrada'}
									</span>
								),
							},
						]}
					/>
					<h3>Traslados sugeridos</h3>
					{datos.sugerencias.length === 0 ? (
						<p className="ayuda">Las estaciones están equilibradas: no hace falta mover nada.</p>
					) : (
						<ul className="lista-simple">
							{datos.sugerencias.map((s, i) => (
								<li key={`${s.origenEstacionId}-${s.destinoEstacionId}-${i}`}>
									<strong>
										{s.cantidad} bici(s): {s.origenNombre} → {s.destinoNombre}
									</strong>
									<br />
									<span className="ayuda">
										{s.motivo}. Bicis: {s.bicicletaCodigos.join(', ')}
									</span>
									<br />
									<button className="boton-chico" disabled={aplicando !== null} onClick={() => aplicar(i)}>
										{aplicando === i ? 'Armando…' : 'Armar movimiento'}
									</button>
								</li>
							))}
						</ul>
					)}
				</>
			)}
		</div>
	);
}

// ------------------------------------------------------------------ inventario

function Inventario() {
	const { datos, cargando, error } = useCarga(() => adminFlotaApi.inventario(), []);
	return (
		<div className="panel-vista">
			<Estado cargando={cargando} error={error} />
			{datos?.map((a) => (
				<div key={a.almacenId}>
					<h3>
						{a.nombre}{' '}
						<span className="pill">
							{a.ocupadas} / {a.capacidad} lugares
						</span>
					</h3>
					<Tabla
						titulo={`Bicis en ${a.nombre}`}
						filas={a.bicicletas}
						clave={(b) => b.id}
						vacio="Este almacén está vacío."
						columnas={[
							{ titulo: 'Bici', celda: (b) => b.codigo },
							{
								titulo: 'Estado',
								celda: (b) => <span className={`pill pill-${b.estado.toLowerCase()}`}>{b.estado.replace('_', ' ')}</span>,
							},
							{ titulo: 'Ingresó', celda: (b) => fechaHora(b.desde) },
							{
								titulo: 'Lleva',
								celda: (b) => (b.dias === null ? 'sin dato' : b.dias === 0 ? 'hoy' : `${b.dias} día(s)`),
							},
						]}
					/>
				</div>
			))}
		</div>
	);
}

// ------------------------------------------------------------------ inconsistencias

function Inconsistencias({ carga }: { carga: ReturnType<typeof useCarga<Inconsistencia[]>> }) {
	const { datos, cargando, error, recargar } = carga;
	const almacenes = useCarga(() => almacenesApi.listar(), []);
	const [fallo, setFallo] = useState<string | null>(null);
	const [aviso, setAviso] = useState<string | null>(null);
	const [aAlmacen, setAAlmacen] = useState<Inconsistencia | null>(null);
	const [almacenId, setAlmacenId] = useState<number | ''>('');

	async function resolver(i: Inconsistencia) {
		setFallo(null);
		try {
			if (i.accion === 'LIBERAR_ANCLAJE') {
				await adminFlotaApi.liberarAnclaje(i.entidadId);
				setAviso('Dock liberado.');
			}
			await recargar();
		} catch (e) {
			setFallo(mensajeDe(e));
		}
	}

	async function mandarAlmacen() {
		if (!aAlmacen || almacenId === '') return;
		setFallo(null);
		try {
			await adminFlotaApi.biciAAlmacen(aAlmacen.entidadId, almacenId);
			setAviso('Bici devuelta al almacén, desactivada para revisarla.');
			setAAlmacen(null);
			await recargar();
		} catch (e) {
			setFallo(mensajeDe(e));
		}
	}

	const columnas: Columna<Inconsistencia>[] = [
		{
			titulo: 'Gravedad',
			celda: (i) => <span className={`pill ${i.severidad === 'ALTA' ? 'pill-en_reparacion' : 'pill'}`}>{i.severidad}</span>,
		},
		{ titulo: 'Qué pasa', celda: (i) => i.descripcion },
		{
			titulo: 'Acción',
			celda: (i) =>
				i.accion === 'LIBERAR_ANCLAJE' ? (
					<button className="boton-chico" onClick={() => resolver(i)}>
						Liberar dock
					</button>
				) : i.accion === 'BICI_A_ALMACEN' ? (
					<button className="boton-chico" onClick={() => setAAlmacen(i)}>
						Mandar a almacén
					</button>
				) : i.accion === 'CERRAR_VIAJE' ? (
					<span className="ayuda">Cerralo desde Datos › Viajes</span>
				) : (
					<span className="ayuda">Revisar a mano</span>
				),
		},
	];

	return (
		<div className="panel-vista">
			<Estado cargando={cargando && !datos} error={error} />
			{aviso && <p className="aviso aviso-ok">{aviso}</p>}
			{fallo && <p className="error">{fallo}</p>}
			{datos && (
				<Tabla
					titulo="Datos que no cuadran"
					filas={datos}
					clave={(i) => `${i.tipo}-${i.entidadId}`}
					columnas={columnas}
					vacio="No hay inconsistencias: bicis, docks y viajes coinciden."
				/>
			)}
			{aAlmacen && (
				<Modal
					title="Mandar la bici a un almacén"
					description="Queda desactivada en ese almacén, lista para revisarla y volver a desplegarla."
					onClose={() => setAAlmacen(null)}
					footer={
						<>
							<button className="boton-secundario" onClick={() => setAAlmacen(null)}>
								Cancelar
							</button>
							<button disabled={almacenId === ''} onClick={mandarAlmacen}>
								Confirmar
							</button>
						</>
					}
				>
					<Field label="Almacén" required>
						<select value={almacenId} onChange={(e) => setAlmacenId(e.target.value ? Number(e.target.value) : '')}>
							<option value="">Elegí un almacén</option>
							{almacenes.datos?.map((a) => (
								<option key={a.id} value={a.id}>
									{a.nombre}
								</option>
							))}
						</select>
					</Field>
				</Modal>
			)}
		</div>
	);
}

// ------------------------------------------------------------------ taller

function Taller() {
	const ordenes = useCarga(() => adminFlotaApi.ordenes(), []);
	const vencidos = useCarga(() => adminFlotaApi.serviceVencidos(), []);
	const [nueva, setNueva] = useState<{ bicicletaId?: number; tipo: TipoOrden } | null>(null);
	const [cerrando, setCerrando] = useState<OrdenReparacion | null>(null);
	const [historial, setHistorial] = useState<OrdenReparacion[] | null>(null);

	function recargar() {
		ordenes.recargar();
		vencidos.recargar();
	}

	const columnas: Columna<OrdenReparacion>[] = [
		{ titulo: 'Orden', celda: (o) => `#${o.id}`, csv: (o) => o.id },
		{ titulo: 'Bici', celda: (o) => o.bicicletaCodigo, csv: (o) => o.bicicletaCodigo },
		{ titulo: 'Tipo', celda: (o) => (o.tipo === 'PREVENTIVO' ? 'Preventivo' : 'Correctivo'), csv: (o) => o.tipo },
		{ titulo: 'Motivo', celda: (o) => o.motivo, csv: (o) => o.motivo },
		{ titulo: 'Abierta', celda: (o) => fechaHora(o.fechaApertura), csv: (o) => o.fechaApertura },
		{
			titulo: 'Estado',
			celda: (o) => (
				<span className={`pill ${o.estado === 'ABIERTA' ? 'pill-en_reparacion' : 'pill-disponible'}`}>{o.estado}</span>
			),
			csv: (o) => o.estado,
		},
		{ titulo: 'Resolución', celda: (o) => o.resolucion ?? '—', csv: (o) => o.resolucion },
		{ titulo: 'Costo', celda: (o) => pesos(o.costo), csv: (o) => o.costo },
		{
			titulo: 'Acciones',
			celda: (o) => (
				<>
					{o.estado === 'ABIERTA' && (
						<button className="boton-chico" onClick={() => setCerrando(o)}>
							Cerrar
						</button>
					)}{' '}
					<button
						className="boton-chico"
						onClick={() => adminFlotaApi.historialBici(o.bicicletaId).then(setHistorial)}
					>
						Historial
					</button>
				</>
			),
		},
	];

	return (
		<div className="panel-vista">
			<div className="tarjeta-encabezado">
				<h3>Órdenes de reparación</h3>
				<button onClick={() => setNueva({ tipo: 'CORRECTIVO' })}>+ Abrir orden</button>
			</div>

			{vencidos.datos && vencidos.datos.length > 0 && (
				<div className="aviso aviso-alerta">
					<strong>Service preventivo pendiente:</strong>
					<ul className="lista-simple">
						{vencidos.datos.map((s) => (
							<li key={s.bicicletaId}>
								{s.codigo}: {s.viajesDesdeUltimoService} viajes desde su último service (cada {s.umbral}){' '}
								<button
									className="boton-chico"
									onClick={() => setNueva({ bicicletaId: s.bicicletaId, tipo: 'PREVENTIVO' })}
								>
									Abrir service
								</button>
							</li>
						))}
					</ul>
				</div>
			)}

			<Estado cargando={ordenes.cargando && !ordenes.datos} error={ordenes.error} />
			{ordenes.datos && (
				<Tabla titulo="Órdenes de reparación" filas={ordenes.datos} clave={(o) => o.id} columnas={columnas} vacio="Todavía no hay órdenes." />
			)}

			{historial && (
				<Modal title="Historial de la bici" onClose={() => setHistorial(null)} ancho>
					<Tabla titulo="Visitas al taller" filas={historial} clave={(o) => o.id} columnas={columnas.slice(0, 8)} />
				</Modal>
			)}
			{nueva && (
				<AbrirOrden
					inicial={nueva}
					onClose={() => setNueva(null)}
					onListo={() => {
						setNueva(null);
						recargar();
					}}
				/>
			)}
			{cerrando && (
				<CerrarOrden
					orden={cerrando}
					onClose={() => setCerrando(null)}
					onListo={() => {
						setCerrando(null);
						recargar();
					}}
				/>
			)}
		</div>
	);
}

function AbrirOrden({
	inicial,
	onClose,
	onListo,
}: {
	inicial: { bicicletaId?: number; tipo: TipoOrden };
	onClose: () => void;
	onListo: () => void;
}) {
	const bicis = useCarga(() => bicicletasApi.listar(), []);
	const almacenes = useCarga(() => almacenesApi.listar(), []);
	const [bicicletaId, setBicicletaId] = useState<number | ''>(inicial.bicicletaId ?? '');
	const [almacenId, setAlmacenId] = useState<number | ''>('');
	const [tipo, setTipo] = useState<TipoOrden>(inicial.tipo);
	const [motivo, setMotivo] = useState(inicial.tipo === 'PREVENTIVO' ? 'Service preventivo por cantidad de viajes' : '');
	const [error, setError] = useState<string | null>(null);

	const bici = bicis.datos?.find((b) => b.id === bicicletaId);
	const necesitaAlmacen = bici?.anclajeId != null;

	async function abrir() {
		setError(null);
		try {
			await adminFlotaApi.abrirOrden({
				bicicletaId: bicicletaId as number,
				almacenId: almacenId === '' ? undefined : almacenId,
				tipo,
				motivo,
			});
			onListo();
		} catch (e) {
			setError(mensajeDe(e, 'no se pudo abrir la orden'));
		}
	}

	return (
		<Modal
			title="Abrir orden de reparación"
			description="La bici pasa a EN_REPARACION en un almacén hasta que cierres la orden."
			onClose={onClose}
			footer={
				<>
					<button className="boton-secundario" onClick={onClose}>
						Cancelar
					</button>
					<button disabled={bicicletaId === '' || !motivo.trim() || (necesitaAlmacen && almacenId === '')} onClick={abrir}>
						Abrir orden
					</button>
				</>
			}
		>
			<Field label="Bicicleta" required>
				<select value={bicicletaId} onChange={(e) => setBicicletaId(e.target.value ? Number(e.target.value) : '')}>
					<option value="">Elegí una bici</option>
					{bicis.datos
						?.filter((b) => b.estado !== 'EN_VIAJE' && b.estado !== 'EN_REPARACION')
						.map((b) => (
							<option key={b.id} value={b.id}>
								{b.codigo} ({b.estado})
							</option>
						))}
				</select>
			</Field>
			{necesitaAlmacen && (
				<Field label="Llevarla a" required helpText="La bici está en una estación: se retira y va a este almacén.">
					<select value={almacenId} onChange={(e) => setAlmacenId(e.target.value ? Number(e.target.value) : '')}>
						<option value="">Elegí un almacén</option>
						{almacenes.datos?.map((a) => (
							<option key={a.id} value={a.id}>
								{a.nombre}
							</option>
						))}
					</select>
				</Field>
			)}
			<Field label="Tipo" required>
				<select value={tipo} onChange={(e) => setTipo(e.target.value as TipoOrden)}>
					<option value="CORRECTIVO">Correctivo (algo falló)</option>
					<option value="PREVENTIVO">Preventivo (service de rutina)</option>
				</select>
			</Field>
			<Field label="Motivo" required>
				<input value={motivo} maxLength={300} onChange={(e) => setMotivo(e.target.value)} />
			</Field>
			{error && <p className="error">{error}</p>}
		</Modal>
	);
}

function CerrarOrden({ orden, onClose, onListo }: { orden: OrdenReparacion; onClose: () => void; onListo: () => void }) {
	const [resolucion, setResolucion] = useState('');
	const [costo, setCosto] = useState('');
	const [error, setError] = useState<string | null>(null);

	async function cerrar() {
		setError(null);
		try {
			await adminFlotaApi.cerrarOrden(orden.id, { resolucion, costo: costo === '' ? undefined : Number(costo) });
			onListo();
		} catch (e) {
			setError(mensajeDe(e, 'no se pudo cerrar la orden'));
		}
	}

	return (
		<Modal
			title={`Cerrar la orden #${orden.id}`}
			description={`La bici ${orden.bicicletaCodigo} vuelve a su almacén, desactivada, lista para desplegarla.`}
			onClose={onClose}
			footer={
				<>
					<button className="boton-secundario" onClick={onClose}>
						Cancelar
					</button>
					<button disabled={!resolucion.trim()} onClick={cerrar}>
						Cerrar orden
					</button>
				</>
			}
		>
			<Field label="Qué se hizo" required>
				<input value={resolucion} maxLength={300} onChange={(e) => setResolucion(e.target.value)} />
			</Field>
			<Field label="Costo ($)" helpText="Opcional.">
				<input type="number" min={0} step="0.01" value={costo} onChange={(e) => setCosto(e.target.value)} />
			</Field>
			{error && <p className="error">{error}</p>}
		</Modal>
	);
}
