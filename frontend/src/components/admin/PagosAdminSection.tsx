import { useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import {
	adminPagosApi,
	type Conciliacion,
	type FilaConciliacion,
	type PagoAdmin,
	type Webhook,
} from '../../api/adminPagos';
import { Field } from '../ui/Field';
import { Modal } from '../ui/Modal';
import { Estado, Pestanas, Tabla, exportarCsv, fechaHora, mensajeDe, pesos, useCarga, type Columna } from './comun';

type Vista = 'pagos' | 'conciliacion' | 'webhooks';

const PILL_ESTADO: Record<string, string> = {
	PAGADO: 'pill-disponible',
	PENDIENTE: 'pill-en_viaje',
	RECHAZADO: 'pill-desactivada',
	ANULADO: 'pill-desactivada',
	REEMBOLSADO: 'pill-en_reparacion',
};

/** Pagos: la tabla global, la conciliación con Mercado Pago y los webhooks recibidos. */
export function PagosAdminSection() {
	const [vista, setVista] = useState<Vista>('pagos');
	return (
		<section className="tarjeta">
			<div className="tarjeta-encabezado">
				<div>
					<h2>Pagos</h2>
					<p className="ayuda">Todos los cobros, devoluciones, conciliación con Mercado Pago y avisos de la pasarela.</p>
				</div>
			</div>
			<Pestanas
				actual={vista}
				onCambio={setVista}
				opciones={[
					{ id: 'pagos', etiqueta: 'Pagos' },
					{ id: 'conciliacion', etiqueta: 'Conciliación' },
					{ id: 'webhooks', etiqueta: 'Webhooks' },
				]}
			/>
			{vista === 'pagos' && <TablaPagos />}
			{vista === 'conciliacion' && <ConciliacionVista />}
			{vista === 'webhooks' && <WebhooksVista />}
		</section>
	);
}

// ------------------------------------------------------------------ pagos

export function TablaPagos() {
	const [params] = useSearchParams();
	const [filtro, setFiltro] = useState({ estado: '', concepto: '', q: params.get('q') ?? '', desde: '', hasta: '' });
	const [aplicado, setAplicado] = useState(filtro);
	const [pagina, setPagina] = useState(0);
	const { datos, cargando, error, recargar } = useCarga(
		() => adminPagosApi.listar({ ...aplicado, pagina }),
		[aplicado, pagina],
	);
	const [reembolsando, setReembolsando] = useState<PagoAdmin | null>(null);
	const [aviso, setAviso] = useState<string | null>(null);
	const [fallo, setFallo] = useState<string | null>(null);

	async function reintentar(p: PagoAdmin) {
		setFallo(null);
		try {
			const r = await adminPagosApi.reintentar(p.id);
			setAviso(`Pago #${p.id}: ahora figura ${r.estado}${r.estadoPasarela ? ` (Mercado Pago: ${r.estadoPasarela})` : ''}.`);
			recargar();
		} catch (e) {
			setFallo(mensajeDe(e));
		}
	}

	async function reintentarTodos() {
		setFallo(null);
		try {
			const r = await adminPagosApi.reintentarPendientes();
			setAviso(`${r.revisados} pendientes revisados: ${r.confirmados} confirmados, ${r.fallidos} con error.`);
			recargar();
		} catch (e) {
			setFallo(mensajeDe(e));
		}
	}

	const columnas: Columna<PagoAdmin>[] = [
		{ titulo: 'Pago', celda: (p) => `#${p.id}`, csv: (p) => p.id },
		{ titulo: 'Fecha', celda: (p) => fechaHora(p.fechaCreacion), csv: (p) => p.fechaCreacion },
		{ titulo: 'Cliente', celda: (p) => p.usuarioEmail, csv: (p) => p.usuarioEmail },
		{ titulo: 'Concepto', celda: (p) => p.detalle, csv: (p) => p.detalle },
		{ titulo: 'Monto', celda: (p) => pesos(p.monto), csv: (p) => p.monto },
		{
			titulo: 'Estado',
			celda: (p) => <span className={`pill ${PILL_ESTADO[p.estado] ?? ''}`}>{p.estado}</span>,
			csv: (p) => p.estado,
		},
		{ titulo: 'Referencia', celda: (p) => p.referenciaPasarela ?? '—', csv: (p) => p.referenciaPasarela },
		{
			titulo: 'Acciones',
			celda: (p) => (
				<>
					{p.estado === 'PAGADO' && (
						<button className="boton-chico" onClick={() => setReembolsando(p)}>
							Reembolsar
						</button>
					)}
					{p.estado === 'PENDIENTE' && (
						<button className="boton-chico" onClick={() => reintentar(p)}>
							Reintentar
						</button>
					)}
					{p.estado === 'REEMBOLSADO' && <span className="ayuda">{p.motivoReembolso}</span>}
				</>
			),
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
				<Field label="Buscar" helpText="Email, número de pago o referencia.">
					<input value={filtro.q} onChange={(e) => setFiltro({ ...filtro, q: e.target.value })} />
				</Field>
				<Field label="Estado">
					<select value={filtro.estado} onChange={(e) => setFiltro({ ...filtro, estado: e.target.value })}>
						<option value="">Todos</option>
						{['PENDIENTE', 'PAGADO', 'RECHAZADO', 'ANULADO', 'REEMBOLSADO'].map((e) => (
							<option key={e}>{e}</option>
						))}
					</select>
				</Field>
				<Field label="Concepto">
					<select value={filtro.concepto} onChange={(e) => setFiltro({ ...filtro, concepto: e.target.value })}>
						<option value="">Todos</option>
						<option value="MEMBRESIA">Membresía</option>
						<option value="TIEMPO_EXTRA">Tiempo extra</option>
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

			<div className="tarjeta-encabezado">
				<button className="boton-secundario" onClick={reintentarTodos}>
					Reintentar todos los pendientes
				</button>
				{datos && (
					<button
						className="boton-secundario"
						onClick={() => exportarCsv('pagos.csv', columnas, datos.content)}
					>
						Exportar esta página (CSV)
					</button>
				)}
			</div>
			{aviso && <p className="aviso aviso-ok">{aviso}</p>}
			{fallo && <p className="error">{fallo}</p>}
			<Estado cargando={cargando && !datos} error={error} />
			{datos && (
				<>
					<Tabla titulo={`${datos.totalElements} pagos`} filas={datos.content} clave={(p) => p.id} columnas={columnas} />
					<Paginador pagina={datos.number} total={datos.totalPages} onCambio={setPagina} />
				</>
			)}

			{reembolsando && (
				<Reembolso
					pago={reembolsando}
					onClose={() => setReembolsando(null)}
					onListo={() => {
						setReembolsando(null);
						setAviso('Pago reembolsado.');
						recargar();
					}}
				/>
			)}
		</div>
	);
}

export function Paginador({ pagina, total, onCambio }: { pagina: number; total: number; onCambio: (p: number) => void }) {
	if (total <= 1) return null;
	return (
		<div className="paginador">
			<button className="boton-chico" disabled={pagina === 0} onClick={() => onCambio(pagina - 1)}>
				← Anterior
			</button>
			<span className="ayuda">
				Página {pagina + 1} de {total}
			</span>
			<button className="boton-chico" disabled={pagina + 1 >= total} onClick={() => onCambio(pagina + 1)}>
				Siguiente →
			</button>
		</div>
	);
}

function Reembolso({ pago, onClose, onListo }: { pago: PagoAdmin; onClose: () => void; onListo: () => void }) {
	const [motivo, setMotivo] = useState('');
	const [error, setError] = useState<string | null>(null);
	const [enviando, setEnviando] = useState(false);

	async function confirmar() {
		setEnviando(true);
		setError(null);
		try {
			await adminPagosApi.reembolsar(pago.id, motivo);
			onListo();
		} catch (e) {
			setError(mensajeDe(e, 'no se pudo reembolsar'));
			setEnviando(false);
		}
	}

	return (
		<Modal
			title={`Reembolsar el pago #${pago.id}`}
			description={`Se devuelven ${pesos(pago.monto)} a ${pago.usuarioEmail}. Con Mercado Pago, el reembolso se hace en MP; si el pago se confirmó a mano, queda registrado y la devolución es por fuera. Si es un plan, se cancela la suscripción que activó. No se puede deshacer.`}
			onClose={onClose}
			footer={
				<>
					<button className="boton-secundario" onClick={onClose}>
						Cancelar
					</button>
					<button disabled={!motivo.trim() || enviando} onClick={confirmar}>
						{enviando ? 'Reembolsando…' : 'Reembolsar'}
					</button>
				</>
			}
		>
			<Field label="Motivo" required helpText="Queda en el registro de auditoría.">
				<input value={motivo} maxLength={300} onChange={(e) => setMotivo(e.target.value)} autoFocus />
			</Field>
			{error && <p className="error">{error}</p>}
		</Modal>
	);
}

// ------------------------------------------------------------------ conciliación

const ETIQUETA_RESULTADO: Record<string, string> = {
	DIFERENCIA_MONTO: 'Monto distinto',
	ESTADO_DISTINTO: 'Estado distinto',
	NO_ENCONTRADO_EN_MP: 'No está en Mercado Pago',
	COBRADO_SIN_REGISTRAR: 'Cobrado sin registrar',
	SIN_PASARELA: 'Confirmado fuera de MP',
	PAGADO_SIN_REFERENCIA: 'Sin referencia',
	SIN_SUSCRIPCION: 'Plan sin suscripción',
};

function ConciliacionVista() {
	const [rango, setRango] = useState({ desde: '', hasta: '' });
	const [aplicado, setAplicado] = useState(rango);
	const { datos, cargando, error } = useCarga<Conciliacion>(
		() => adminPagosApi.conciliacion(aplicado.desde || undefined, aplicado.hasta || undefined),
		[aplicado],
	);

	const columnas: Columna<FilaConciliacion>[] = [
		{ titulo: 'Pago', celda: (f) => `#${f.pagoId}`, csv: (f) => f.pagoId },
		{ titulo: 'Cliente', celda: (f) => f.usuarioEmail, csv: (f) => f.usuarioEmail },
		{ titulo: 'Acá', celda: (f) => `${pesos(f.montoRegistrado)} · ${f.estado}`, csv: (f) => f.montoRegistrado },
		{
			titulo: 'Mercado Pago',
			celda: (f) => (f.estadoPasarela ? `${pesos(f.montoPasarela)} · ${f.estadoPasarela}` : '—'),
			csv: (f) => f.estadoPasarela,
		},
		{
			titulo: 'Resultado',
			celda: (f) => <span className="pill pill-en_reparacion">{ETIQUETA_RESULTADO[f.resultado] ?? f.resultado}</span>,
			csv: (f) => f.resultado,
		},
		{ titulo: 'Detalle', celda: (f) => f.detalle, csv: (f) => f.detalle },
	];

	return (
		<div className="panel-vista">
			<form
				className="filtros-admin"
				onSubmit={(e) => {
					e.preventDefault();
					setAplicado(rango);
				}}
			>
				<Field label="Desde" helpText="Vacío = últimos 30 días.">
					<input type="date" value={rango.desde} onChange={(e) => setRango({ ...rango, desde: e.target.value })} />
				</Field>
				<Field label="Hasta">
					<input type="date" value={rango.hasta} onChange={(e) => setRango({ ...rango, hasta: e.target.value })} />
				</Field>
				<button type="submit">Conciliar</button>
			</form>
			<Estado cargando={cargando} error={error} />
			{datos && (
				<>
					<p className={`aviso ${datos.conDiferencias === 0 ? 'aviso-ok' : 'aviso-alerta'}`}>
						{datos.modo === 'SIMULADA'
							? 'Modo simulado: no hay Mercado Pago contra quién comparar, solo se revisa la coherencia interna. '
							: 'Comparado contra la API de Mercado Pago. '}
						{datos.revisados} pagos revisados, {datos.conDiferencias} con diferencias. Cobrado registrado:{' '}
						{pesos(datos.totalRegistrado)}
						{datos.totalPasarela !== null && ` · confirmado en Mercado Pago: ${pesos(datos.totalPasarela)}`}.
						{datos.sinRevisar > 0 && ` ${datos.sinRevisar} pagos quedaron sin revisar (tope de consultas): acotá el rango.`}
					</p>
					<Tabla titulo="Pagos para revisar" filas={datos.filas} clave={(f) => f.pagoId} columnas={columnas} vacio="Todo coincide." />
				</>
			)}
		</div>
	);
}

// ------------------------------------------------------------------ webhooks

function WebhooksVista() {
	const [resultado, setResultado] = useState('');
	const [pagina, setPagina] = useState(0);
	const { datos, cargando, error, recargar } = useCarga(
		() => adminPagosApi.webhooks(resultado || undefined, pagina),
		[resultado, pagina],
	);
	const [fallo, setFallo] = useState<string | null>(null);
	const [aviso, setAviso] = useState<string | null>(null);

	async function reprocesar(w: Webhook) {
		setFallo(null);
		try {
			await adminPagosApi.reprocesarWebhook(w.id);
			setAviso(`Webhook #${w.id} reprocesado.`);
			recargar();
		} catch (e) {
			setFallo(mensajeDe(e));
			recargar();
		}
	}

	const columnas: Columna<Webhook>[] = [
		{ titulo: 'Recibido', celda: (w) => fechaHora(w.fechaRecepcion) },
		{ titulo: 'Tipo', celda: (w) => w.tipo ?? '—' },
		{ titulo: 'Pago de MP', celda: (w) => w.paymentId ?? '—' },
		{
			titulo: 'Resultado',
			celda: (w) => (
				<span className={`pill ${w.resultado === 'PROCESADO' ? 'pill-disponible' : w.resultado === 'IGNORADO' ? '' : 'pill-en_reparacion'}`}>
					{w.resultado.replace('_', ' ')}
				</span>
			),
		},
		{ titulo: 'Detalle', celda: (w) => w.detalle ?? '—' },
		{ titulo: 'Reintentos', celda: (w) => w.reintentos },
		{
			titulo: 'Acciones',
			celda: (w) =>
				w.resultado === 'ERROR' || w.resultado === 'RECIBIDO' ? (
					<button className="boton-chico" onClick={() => reprocesar(w)}>
						Reprocesar
					</button>
				) : null,
		},
	];

	return (
		<div className="panel-vista">
			<Field label="Mostrar">
				<select
					value={resultado}
					onChange={(e) => {
						setPagina(0);
						setResultado(e.target.value);
					}}
				>
					<option value="">Todos</option>
					<option value="ERROR">Solo fallidos</option>
					<option value="FIRMA_INVALIDA">Firma inválida</option>
					<option value="PROCESADO">Procesados</option>
					<option value="IGNORADO">Ignorados</option>
				</select>
			</Field>
			{aviso && <p className="aviso aviso-ok">{aviso}</p>}
			{fallo && <p className="error">{fallo}</p>}
			<Estado cargando={cargando && !datos} error={error} />
			{datos && (
				<>
					<Tabla
						titulo={`${datos.totalElements} webhooks`}
						filas={datos.content}
						clave={(w) => w.id}
						columnas={columnas}
						vacio="Todavía no llegó ningún aviso de Mercado Pago."
					/>
					<Paginador pagina={datos.number} total={datos.totalPages} onCambio={setPagina} />
				</>
			)}
		</div>
	);
}
