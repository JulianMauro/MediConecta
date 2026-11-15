import { useState } from 'react';
import { cuponesApi, type Cupon, type TipoCupon } from '../../api/adminComercial';
import { membresiasApi } from '../../api/membresias';
import { Field } from '../ui/Field';
import { Modal } from '../ui/Modal';
import { Estado, Tabla, fechaHora, mensajeDe, pesos, useCarga, type Columna } from './comun';

const FORM_VACIO = {
	codigo: '',
	descripcion: '',
	tipo: 'PORCENTAJE' as TipoCupon,
	valor: 10,
	membresiaId: '' as number | '',
	vigenteDesde: '',
	vigenteHasta: '',
	usosMaximos: '' as number | '',
};

const aIso = (local: string) => (local ? new Date(local).toISOString() : undefined);

/** Cupones y descuentos: el admin los crea y el cliente los escribe al contratar un plan. */
export function CuponesSection() {
	const cupones = useCarga(() => cuponesApi.listar(), []);
	const planes = useCarga(() => membresiasApi.listar(), []);
	const [editandoId, setEditandoId] = useState<number | null>(null);
	const [abierto, setAbierto] = useState(false);
	const [form, setForm] = useState(FORM_VACIO);
	const [error, setError] = useState<string | null>(null);

	function abrirNuevo() {
		setEditandoId(null);
		setForm(FORM_VACIO);
		setError(null);
		setAbierto(true);
	}

	function abrirEditar(c: Cupon) {
		setEditandoId(c.id);
		setForm({
			codigo: c.codigo,
			descripcion: c.descripcion ?? '',
			tipo: c.tipo,
			valor: c.valor,
			membresiaId: c.membresiaId ?? '',
			vigenteDesde: c.vigenteDesde ? c.vigenteDesde.slice(0, 16) : '',
			vigenteHasta: c.vigenteHasta ? c.vigenteHasta.slice(0, 16) : '',
			usosMaximos: c.usosMaximos ?? '',
		});
		setError(null);
		setAbierto(true);
	}

	async function guardar() {
		setError(null);
		const req = {
			codigo: form.codigo,
			descripcion: form.descripcion.trim() || undefined,
			tipo: form.tipo,
			valor: form.valor,
			membresiaId: form.membresiaId === '' ? null : form.membresiaId,
			vigenteDesde: aIso(form.vigenteDesde),
			vigenteHasta: aIso(form.vigenteHasta),
			usosMaximos: form.usosMaximos === '' ? null : form.usosMaximos,
		};
		try {
			if (editandoId !== null) {
				await cuponesApi.actualizar(editandoId, req);
			} else {
				await cuponesApi.crear(req);
			}
			setAbierto(false);
			cupones.recargar();
		} catch (e) {
			setError(mensajeDe(e, 'no se pudo guardar el cupón'));
		}
	}

	async function alternar(c: Cupon) {
		await (c.activo ? cuponesApi.desactivar(c.id) : cuponesApi.activar(c.id));
		cupones.recargar();
	}

	const columnas: Columna<Cupon>[] = [
		{ titulo: 'Código', celda: (c) => <strong>{c.codigo}</strong> },
		{
			titulo: 'Descuento',
			celda: (c) => (c.tipo === 'PORCENTAJE' ? `${c.valor} %` : pesos(c.valor)),
		},
		{ titulo: 'Plan', celda: (c) => c.membresiaNombre ?? 'Todos' },
		{
			titulo: 'Vigencia',
			celda: (c) =>
				c.vigenteDesde || c.vigenteHasta ? `${fechaHora(c.vigenteDesde)} a ${fechaHora(c.vigenteHasta)}` : 'Sin fechas',
		},
		{ titulo: 'Usos', celda: (c) => (c.usosMaximos ? `${c.usos} de ${c.usosMaximos}` : `${c.usos}`) },
		{
			titulo: 'Estado',
			celda: (c) => (
				<span className={`pill ${c.utilizable ? 'pill-disponible' : 'pill-desactivada'}`}>
					{c.utilizable ? 'Se puede usar' : c.activo ? 'Vencido o agotado' : 'Desactivado'}
				</span>
			),
		},
		{
			titulo: 'Acciones',
			celda: (c) => (
				<>
					<button className="boton-chico" onClick={() => abrirEditar(c)}>
						Editar
					</button>{' '}
					<button className="boton-chico" onClick={() => alternar(c)}>
						{c.activo ? 'Desactivar' : 'Activar'}
					</button>
				</>
			),
		},
	];

	return (
		<section className="tarjeta">
			<div className="tarjeta-encabezado">
				<div>
					<h2>Cupones</h2>
					<p className="ayuda">
						Códigos de descuento para contratar un plan. Cada cliente puede usar un cupón una sola vez; un pago que se
						cae (rechazado o anulado) libera el uso.
					</p>
				</div>
				<button onClick={abrirNuevo}>+ Nuevo cupón</button>
			</div>
			<Estado cargando={cupones.cargando && !cupones.datos} error={cupones.error} />
			{cupones.datos && (
				<Tabla titulo="Cupones" filas={cupones.datos} clave={(c) => c.id} columnas={columnas} vacio="Todavía no hay cupones." />
			)}

			{abierto && (
				<Modal
					title={editandoId !== null ? 'Editar cupón' : 'Nuevo cupón'}
					onClose={() => setAbierto(false)}
					footer={
						<>
							<button className="boton-secundario" onClick={() => setAbierto(false)}>
								Cancelar
							</button>
							<button disabled={!form.codigo.trim() || !(form.valor > 0)} onClick={guardar}>
								Guardar
							</button>
						</>
					}
				>
					<Field label="Código" required helpText="Lo que escribe el cliente. Se guarda en mayúsculas, sin espacios.">
						<input value={form.codigo} maxLength={40} onChange={(e) => setForm({ ...form, codigo: e.target.value })} autoFocus />
					</Field>
					<Field label="Descripción" helpText="Para vos: de qué campaña es.">
						<input value={form.descripcion} maxLength={200} onChange={(e) => setForm({ ...form, descripcion: e.target.value })} />
					</Field>
					<div className="formulario-2col">
						<Field label="Tipo" required>
							<select value={form.tipo} onChange={(e) => setForm({ ...form, tipo: e.target.value as TipoCupon })}>
								<option value="PORCENTAJE">Porcentaje</option>
								<option value="MONTO_FIJO">Monto fijo ($)</option>
							</select>
						</Field>
						<Field label={form.tipo === 'PORCENTAJE' ? 'Porcentaje' : 'Monto'} required>
							<input
								type="number"
								min={0.01}
								max={form.tipo === 'PORCENTAJE' ? 100 : undefined}
								step="0.01"
								value={form.valor}
								onChange={(e) => setForm({ ...form, valor: Number(e.target.value) })}
							/>
						</Field>
					</div>
					<Field label="Plan" helpText="Si elegís uno, el cupón solo vale para ese plan.">
						<select
							value={form.membresiaId}
							onChange={(e) => setForm({ ...form, membresiaId: e.target.value ? Number(e.target.value) : '' })}
						>
							<option value="">Todos los planes</option>
							{planes.datos?.map((p) => (
								<option key={p.id} value={p.id}>
									{p.nombre}
								</option>
							))}
						</select>
					</Field>
					<div className="formulario-2col">
						<Field label="Vale desde">
							<input type="datetime-local" value={form.vigenteDesde} onChange={(e) => setForm({ ...form, vigenteDesde: e.target.value })} />
						</Field>
						<Field label="Vale hasta">
							<input type="datetime-local" value={form.vigenteHasta} onChange={(e) => setForm({ ...form, vigenteHasta: e.target.value })} />
						</Field>
					</div>
					<Field label="Usos máximos" helpText="Vacío = sin tope.">
						<input
							type="number"
							min={1}
							value={form.usosMaximos}
							onChange={(e) => setForm({ ...form, usosMaximos: e.target.value ? Number(e.target.value) : '' })}
						/>
					</Field>
					{error && <p className="error">{error}</p>}
				</Modal>
			)}
		</section>
	);
}
