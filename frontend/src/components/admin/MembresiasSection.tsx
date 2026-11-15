import { useEffect, useState } from 'react';
import { membresiasApi, type HistorialPrecio } from '../../api/membresias';
import { fechaHora, pesos } from './comun';
import { ApiError } from '../../api/client';
import { Modal } from '../ui/Modal';
import { Field } from '../ui/Field';
import type { MembresiaResponse, TipoMembresia } from '../../types/dto';

const FORM_VACIO = {
	nombre: '',
	tipo: 'MENSUAL' as TipoMembresia,
	tiempoPermitidoMinutos: 30,
	precio: 1000,
	tarifaMinutoExtra: 50,
	viajesPorDia: 3,
	tiempoEsperaMinutos: 30,
	descripcion: '',
	promocional: false,
	promoHasta: '',
};

const DURACION_LABEL: Record<TipoMembresia, string> = {
	INDIVIDUAL: '1 día',
	SEMANAL: '7 días',
	MENSUAL: '30 días',
};

export function MembresiasSection() {
	const [membresias, setMembresias] = useState<MembresiaResponse[]>([]);
	const [modalAbierto, setModalAbierto] = useState(false);
	const [form, setForm] = useState(FORM_VACIO);
	const [error, setError] = useState<string | null>(null);
	const [guardando, setGuardando] = useState(false);
	const [editandoId, setEditandoId] = useState<number | null>(null);
	const [historial, setHistorial] = useState<{ nombre: string; filas: HistorialPrecio[] } | null>(null);

	function recargar() {
		membresiasApi.listar().then(setMembresias);
	}

	useEffect(recargar, []);

	function abrirEditar(m: MembresiaResponse) {
		setEditandoId(m.id);
		setForm({
			nombre: m.nombre,
			tipo: m.tipo,
			tiempoPermitidoMinutos: m.tiempoPermitidoMinutos,
			precio: m.precio,
			tarifaMinutoExtra: m.tarifaMinutoExtra,
			viajesPorDia: m.viajesPorDia,
			tiempoEsperaMinutos: m.tiempoEsperaMinutos,
			descripcion: m.descripcion ?? '',
			promocional: m.promocional,
			promoHasta: m.promoHasta ? m.promoHasta.slice(0, 16) : '',
		});
		setError(null);
		setModalAbierto(true);
	}

	async function verHistorial(m: MembresiaResponse) {
		setHistorial({ nombre: m.nombre, filas: await membresiasApi.historialPrecios(m.id) });
	}

	async function reactivar(id: number) {
		await membresiasApi.reactivar(id);
		recargar();
	}

	function abrirCrear() {
		setEditandoId(null);
		setForm(FORM_VACIO);
		setError(null);
		setModalAbierto(true);
	}

	async function crear() {
		setError(null);
		setGuardando(true);
		try {
			const req = {
				...form,
				descripcion: form.descripcion.trim() || undefined,
				promoHasta: form.promocional && form.promoHasta ? new Date(form.promoHasta).toISOString() : undefined,
			};
			if (editandoId !== null) {
				await membresiasApi.actualizar(editandoId, req);
			} else {
				await membresiasApi.crear(req);
			}
			setModalAbierto(false);
			recargar();
		} catch (err) {
			setError(err instanceof ApiError ? err.message : 'no se pudo guardar la membresía');
		} finally {
			setGuardando(false);
		}
	}

	async function desactivar(id: number) {
		await membresiasApi.desactivar(id);
		recargar();
	}

	return (
		<section className="tarjeta">
			<div className="tarjeta-encabezado">
				<div>
					<h2>Membresías</h2>
					<p className="ayuda">
						Todo plan hay que contratarlo y pagarlo antes de poder sacar una bici — no existe una tarifa
						automática. La duración depende del tipo: Individual dura 1 día, Semanal 7 días, Mensual 30 días.
					</p>
				</div>
				<button onClick={abrirCrear}>+ Nueva membresía</button>
			</div>

			{/* La tabla scrollea dentro de su caja: sin esto se desborda de la tarjeta.
			    tabla-apilable: ver PagosSection. */}
			<div className="tabla-scroll">
				<table className="tabla tabla-apilable" role="table">
					<caption>Planes de membresía configurados en el sistema</caption>
					<thead role="rowgroup">
						<tr role="row">
							<th scope="col" role="columnheader">Nombre</th>
							<th scope="col" role="columnheader">Tipo</th>
							<th scope="col" role="columnheader">Dura</th>
							<th scope="col" role="columnheader">Min./viaje</th>
							<th scope="col" role="columnheader">Viajes/día</th>
							<th scope="col" role="columnheader">Espera</th>
							<th scope="col" role="columnheader">Precio</th>
							<th scope="col" role="columnheader">$/min extra</th>
							<th scope="col" role="columnheader">Activa</th>
							<th scope="col" role="columnheader"><span className="solo-lectores">Acciones</span></th>
						</tr>
					</thead>
					<tbody role="rowgroup">
						{membresias.map((m) => (
							<tr role="row" key={m.id}>
								<td role="cell" data-label="Nombre">
									{m.nombre}
									{m.promocional && (
										<span className="pill pill-en_reparacion">{m.promoVencida ? 'promo vencida' : 'promo'}</span>
									)}
								</td>
								<td role="cell" data-label="Tipo">{m.tipo}</td>
								<td role="cell" data-label="Dura">{m.duracionDias} día(s)</td>
								<td role="cell" data-label="Min./viaje">{m.tiempoPermitidoMinutos}</td>
								<td role="cell" data-label="Viajes/día">{m.viajesPorDia}</td>
								<td role="cell" data-label="Espera">{m.tiempoEsperaMinutos} min</td>
								<td role="cell" data-label="Precio">${m.precio}</td>
								<td role="cell" data-label="$/min extra">${m.tarifaMinutoExtra}</td>
								<td role="cell" data-label="Activa">{m.activa ? 'sí' : 'no'}</td>
								<td role="cell" className="tabla-acciones">
									<button className="boton-chico" onClick={() => abrirEditar(m)}>
										Editar
									</button>{' '}
									<button className="boton-chico" onClick={() => verHistorial(m)}>
										Precios
									</button>{' '}
									{m.activa ? (
										<button className="boton-chico" onClick={() => desactivar(m.id)}>
											Desactivar
										</button>
									) : (
										<button className="boton-chico" onClick={() => reactivar(m.id)}>
											Reactivar
										</button>
									)}
								</td>
							</tr>
						))}
						{membresias.length === 0 && (
							<tr role="row">
								<td role="cell" colSpan={10} className="ayuda">
									Todavía no hay membresías.
								</td>
							</tr>
						)}
					</tbody>
				</table>
			</div>

			{modalAbierto && (
				<Modal
					title={editandoId !== null ? 'Editar membresía' : 'Nueva membresía'}
					description="Un plan que el cliente contrata y paga por adelantado. Mientras esté vigente, define cuántos viajes puede hacer por día, cuánto dura cada viaje y cuánto tiene que esperar entre uno y el siguiente."
					onClose={() => setModalAbierto(false)}
					footer={
						<>
							<button className="boton-secundario" onClick={() => setModalAbierto(false)}>
								Cancelar
							</button>
							<button onClick={crear} disabled={!form.nombre || guardando}>
								{guardando ? 'Guardando...' : editandoId !== null ? 'Guardar cambios' : 'Crear membresía'}
							</button>
						</>
					}
				>
					<Field label="Nombre" required helpText="Cómo lo va a ver el cliente al elegir un plan.">
						<input value={form.nombre} onChange={(e) => setForm({ ...form, nombre: e.target.value })} autoFocus />
					</Field>
					<Field label="Duración del plan" required helpText={`Una vez contratado y pagado, el plan queda vigente ${DURACION_LABEL[form.tipo]} desde el momento del pago.`}>
						<select value={form.tipo} onChange={(e) => setForm({ ...form, tipo: e.target.value as TipoMembresia })}>
							<option value="INDIVIDUAL">Individual (1 día)</option>
							<option value="SEMANAL">Semanal (7 días)</option>
							<option value="MENSUAL">Mensual (30 días)</option>
						</select>
					</Field>
					<div className="formulario-2col">
						<Field label="Minutos por viaje" required helpText="Tiempo máximo de cada viaje antes de considerarse tiempo excedido.">
							<input
								type="number"
								min={1}
								value={form.tiempoPermitidoMinutos}
								onChange={(e) => setForm({ ...form, tiempoPermitidoMinutos: Number(e.target.value) })}
							/>
						</Field>
						<Field label="Viajes por día" required helpText="Cuántas veces por día puede sacar una bici mientras el plan esté vigente.">
							<input
								type="number"
								min={1}
								value={form.viajesPorDia}
								onChange={(e) => setForm({ ...form, viajesPorDia: Number(e.target.value) })}
							/>
						</Field>
					</div>
					<Field
						label="Espera entre viajes (minutos)"
						required
						helpText="Cuánto tiempo tiene que pasar desde que devuelve una bici hasta que puede sacar otra. Poné 0 si no querés exigir espera."
					>
						<input
							type="number"
							min={0}
							value={form.tiempoEsperaMinutos}
							onChange={(e) => setForm({ ...form, tiempoEsperaMinutos: Number(e.target.value) })}
						/>
					</Field>
					<div className="formulario-2col">
						<Field label="Precio" required helpText="Lo que paga el cliente al contratar el plan.">
							<input
								type="number"
								min={0}
								value={form.precio}
								onChange={(e) => setForm({ ...form, precio: Number(e.target.value) })}
							/>
						</Field>
						<Field label="$/min extra" required helpText="Cuánto se cobra por cada minuto que un viaje se pasa del límite.">
							<input
								type="number"
								min={0}
								value={form.tarifaMinutoExtra}
								onChange={(e) => setForm({ ...form, tarifaMinutoExtra: Number(e.target.value) })}
							/>
						</Field>
					</div>
					<Field label="Beneficios" helpText="Texto libre que ve el cliente en la página de planes (opcional).">
						<input
							value={form.descripcion}
							maxLength={500}
							onChange={(e) => setForm({ ...form, descripcion: e.target.value })}
						/>
					</Field>
					<Field label="Plan promocional" helpText="Marcalo para una oferta; con fecha de fin deja de poder contratarse solo.">
						<label>
							<input
								type="checkbox"
								checked={form.promocional}
								onChange={(e) => setForm({ ...form, promocional: e.target.checked })}
							/>{' '}
							Es una promoción
						</label>
					</Field>
					{form.promocional && (
						<Field label="Vale hasta" helpText="Vacío = sin fecha de fin.">
							<input
								type="datetime-local"
								value={form.promoHasta}
								onChange={(e) => setForm({ ...form, promoHasta: e.target.value })}
							/>
						</Field>
					)}
					{error && <p className="error">{error}</p>}
				</Modal>
			)}
			{historial && (
				<Modal title={`Historial de precios — ${historial.nombre}`} onClose={() => setHistorial(null)} ancho>
					<div className="tabla-scroll">
						<table className="tabla">
							<thead>
								<tr>
									<th scope="col">Fecha</th>
									<th scope="col">Precio</th>
									<th scope="col">Minuto extra</th>
									<th scope="col">Lo cambió</th>
								</tr>
							</thead>
							<tbody>
								{historial.filas.map((h) => (
									<tr key={h.id}>
										<td>{fechaHora(h.fecha)}</td>
										<td>
											{h.precioAnterior === null ? pesos(h.precioNuevo) : `${pesos(h.precioAnterior)} → ${pesos(h.precioNuevo)}`}
										</td>
										<td>
											{h.tarifaAnterior === null ? pesos(h.tarifaNueva) : `${pesos(h.tarifaAnterior)} → ${pesos(h.tarifaNueva)}`}
										</td>
										<td>{h.adminEmail ?? '—'}</td>
									</tr>
								))}
							</tbody>
						</table>
					</div>
				</Modal>
			)}
		</section>
	);
}
