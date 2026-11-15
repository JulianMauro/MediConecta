import { useEffect, useState } from 'react';
import { almacenesApi } from '../../api/almacenes';
import { ApiError } from '../../api/client';
import { Modal } from '../ui/Modal';
import { Field } from '../ui/Field';
import type { AlmacenResponse } from '../../types/dto';

const FORM_VACIO = { nombre: '', direccion: '', capacidad: 50 };

interface Props {
	onCambio?: () => void;
}

export function AlmacenesSection({ onCambio }: Props) {
	const [almacenes, setAlmacenes] = useState<AlmacenResponse[]>([]);
	const [modalAbierto, setModalAbierto] = useState(false);
	const [form, setForm] = useState(FORM_VACIO);
	const [error, setError] = useState<string | null>(null);
	const [guardando, setGuardando] = useState(false);
	const [editandoId, setEditandoId] = useState<number | null>(null);

	function recargar() {
		almacenesApi.listar().then(setAlmacenes);
	}

	useEffect(recargar, []);

	function abrirEditar(a: AlmacenResponse) {
		setEditandoId(a.id);
		setForm({ nombre: a.nombre, direccion: a.direccion, capacidad: a.capacidad });
		setError(null);
		setModalAbierto(true);
	}

	async function eliminar(a: AlmacenResponse) {
		if (!window.confirm(`¿Borrar el almacén "${a.nombre}"? Solo se puede si está vacío y sin historial.`)) return;
		try {
			await almacenesApi.eliminar(a.id);
			recargar();
			onCambio?.();
		} catch (err) {
			window.alert(err instanceof ApiError ? err.message : 'no se pudo borrar el almacén');
		}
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
			if (editandoId !== null) {
				await almacenesApi.actualizar(editandoId, form);
			} else {
				await almacenesApi.crear(form);
			}
			setModalAbierto(false);
			recargar();
			onCambio?.();
		} catch (err) {
			setError(err instanceof ApiError ? err.message : 'no se pudo guardar el almacén');
		} finally {
			setGuardando(false);
		}
	}

	return (
		<section className="tarjeta">
			<div className="tarjeta-encabezado">
				<div>
					<h2>Almacenes</h2>
					<p className="ayuda">Dónde se guardan y reparan las bicis que no están en circulación.</p>
				</div>
				<button onClick={abrirCrear}>+ Nuevo almacén</button>
			</div>

			<ul className="lista-simple">
				{almacenes.map((a) => (
					<li key={a.id}>
						<strong>{a.nombre}</strong> — {a.direccion} <span className="pill">{a.capacidad} lugares</span>{' '}
						<button className="boton-chico" onClick={() => abrirEditar(a)}>
							Editar
						</button>{' '}
						<button className="boton-chico" onClick={() => eliminar(a)}>
							Borrar
						</button>
					</li>
				))}
				{almacenes.length === 0 && <li className="ayuda">Todavía no creaste ningún almacén.</li>}
			</ul>

			{modalAbierto && (
				<Modal
					title={editandoId !== null ? 'Editar almacén' : 'Nuevo almacén'}
					description="Depósito administrado solo por admins: acá entran las bicis nuevas y las que se retiran de circulación para reparar."
					onClose={() => setModalAbierto(false)}
					footer={
						<>
							<button className="boton-secundario" onClick={() => setModalAbierto(false)}>
								Cancelar
							</button>
							<button onClick={crear} disabled={!form.nombre || !form.direccion || guardando}>
								{guardando ? 'Guardando...' : editandoId !== null ? 'Guardar cambios' : 'Crear almacén'}
							</button>
						</>
					}
				>
					<Field label="Nombre" required helpText="Cómo se va a identificar este almacén.">
						<input value={form.nombre} onChange={(e) => setForm({ ...form, nombre: e.target.value })} autoFocus />
					</Field>
					<Field label="Dirección" required helpText="Ubicación física del depósito.">
						<input value={form.direccion} onChange={(e) => setForm({ ...form, direccion: e.target.value })} />
					</Field>
					<Field label="Capacidad" required helpText="Cantidad máxima de bicis que entran en este almacén.">
						<input
							type="number"
							min={1}
							value={form.capacidad}
							onChange={(e) => setForm({ ...form, capacidad: Number(e.target.value) })}
						/>
					</Field>
					{error && <p className="error">{error}</p>}
				</Modal>
			)}
		</section>
	);
}
