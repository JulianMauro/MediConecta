import { useEffect, useState } from 'react';
import { usuariosApi } from '../../api/usuarios';
import { ApiError } from '../../api/client';
import { Modal } from '../ui/Modal';
import { Field } from '../ui/Field';
import { nombreRol } from '../../lib/roles';
import type { Rol, UsuarioResponse } from '../../types/dto';

const FORM_VACIO = {
	nombre: '',
	apellido: '',
	email: '',
	dni: '',
	telefono: '',
	rol: 'CLIENTE' as Rol,
	password: '',
	confirmacion: '',
};

/** Mismas reglas que UsuarioService: 8 para un cliente, 12 con letras y numeros para el personal del panel. */
function problemaPassword(password: string, rol: Rol): string | null {
	if (password.length > 72) return 'La contraseña no puede superar los 72 caracteres.';
	if (rol !== 'CLIENTE') {
		if (password.length < 12 || !/[a-zA-Z]/.test(password) || !/\d/.test(password)) {
			return 'Para el personal del panel: al menos 12 caracteres, con letras y números.';
		}
	} else if (password.length < 8) {
		return 'Al menos 8 caracteres.';
	}
	return null;
}

/**
 * Usuarios ocultos de la lista, guardados en este navegador. Es solo una preferencia
 * de vista (por ejemplo, para no ver las cuentas de prueba): no cambia nada de la
 * cuenta en el backend.
 */
const OCULTOS_KEY = 'peoplebikes.usuariosOcultos';
const ACTUALIZAR_CADA_MS = 5_000;

function leerOcultos(): Set<number> {
	try {
		const ids = JSON.parse(localStorage.getItem(OCULTOS_KEY) ?? '[]');
		return new Set(Array.isArray(ids) ? ids.filter((id) => typeof id === 'number') : []);
	} catch {
		return new Set();
	}
}

function guardarOcultos(ocultos: Set<number>) {
	try {
		localStorage.setItem(OCULTOS_KEY, JSON.stringify([...ocultos]));
	} catch {
		// Sin almacenamiento (modo privado): se oculta igual hasta recargar.
	}
}

/**
 * Alta de cuentas desde el panel. Es el unico lugar donde se puede crear un ADMIN:
 * el registro publico siempre crea CLIENTE. La validacion de aca es solo para
 * avisar antes; la que cuenta es la del backend (@PreAuthorize + UsuarioService).
 */
export function UsuariosSection() {
	const [usuarios, setUsuarios] = useState<UsuarioResponse[]>([]);
	const [modalAbierto, setModalAbierto] = useState(false);
	const [form, setForm] = useState(FORM_VACIO);
	const [error, setError] = useState<string | null>(null);
	const [guardando, setGuardando] = useState(false);
	const [ocultos, setOcultos] = useState<Set<number>>(leerOcultos);
	const [mostrarOcultos, setMostrarOcultos] = useState(false);

	const [errorPrueba, setErrorPrueba] = useState<string | null>(null);

	/** A diferencia de "Ocultar" (una preferencia de este navegador), esto lo guarda el backend: los reportes la excluyen. */
	function alternarPrueba(u: UsuarioResponse) {
		setErrorPrueba(null);
		usuariosApi
			.marcarPrueba(u.id, !u.esPrueba)
			.then((actualizado) => setUsuarios((prev) => prev.map((x) => (x.id === actualizado.id ? actualizado : x))))
			.catch((e: unknown) => setErrorPrueba(e instanceof ApiError ? e.message : 'No se pudo cambiar la marca de prueba.'));
	}

	function alternarOculto(id: number) {
		const nuevos = new Set(ocultos);
		if (nuevos.has(id)) nuevos.delete(id);
		else nuevos.add(id);
		guardarOcultos(nuevos);
		setOcultos(nuevos);
	}

	const cantidadOcultos = usuarios.filter((u) => ocultos.has(u.id)).length;
	const visibles = mostrarOcultos ? usuarios : usuarios.filter((u) => !ocultos.has(u.id));

	function recargar() {
		// Si una consulta falla (red, sesion vencida) queda la ultima lista y se reintenta en el proximo ciclo.
		usuariosApi.listar().then(setUsuarios).catch(() => {});
	}

	// Polling, igual que useUsuariosActivos: no hay push desde el backend, y asi los
	// que se registran en clase aparecen solos. Con la pestaña en segundo plano no
	// se consulta.
	useEffect(() => {
		recargar();
		const intervalo = setInterval(() => {
			if (document.visibilityState === 'visible') recargar();
		}, ACTUALIZAR_CADA_MS);
		return () => clearInterval(intervalo);
	}, []);

	function abrirCrear() {
		setForm(FORM_VACIO);
		setError(null);
		setModalAbierto(true);
	}

	function cerrar() {
		// La password no queda en memoria del formulario despues de cerrar.
		setForm(FORM_VACIO);
		setModalAbierto(false);
	}

	const errorPassword = form.password ? problemaPassword(form.password, form.rol) : null;
	const noCoinciden = form.confirmacion !== '' && form.confirmacion !== form.password;
	const completo = form.nombre && form.apellido && form.email && form.password && form.confirmacion;

	async function crear() {
		setError(null);
		setGuardando(true);
		try {
			const { confirmacion: _, ...datos } = form;
			await usuariosApi.crear({
				...datos,
				dni: datos.dni || undefined,
				telefono: datos.telefono || undefined,
			});
			cerrar();
			recargar();
		} catch (err) {
			setError(err instanceof ApiError ? err.message : 'no se pudo crear el usuario');
		} finally {
			setGuardando(false);
		}
	}

	return (
		<section className="tarjeta">
			<div className="tarjeta-encabezado">
				<div>
					<h2>Usuarios</h2>
					<p className="ayuda">
						Cuentas del sistema. Desde acá se crean clientes y también otros admins: es el único lugar donde se
						puede dar el rol de admin.
					</p>
				</div>
				<button onClick={abrirCrear}>+ Nuevo usuario</button>
			</div>

			<label className="check">
				<input type="checkbox" checked={mostrarOcultos} onChange={(e) => setMostrarOcultos(e.target.checked)} />
				Mostrar ocultos ({cantidadOcultos})
			</label>

			{errorPrueba && (
				<p className="aviso aviso-alerta" role="alert">
					{errorPrueba}
				</p>
			)}
			<p className="ayuda">
				"Prueba" marca la cuenta para que los reportes la dejen afuera (en todos los navegadores). "Ocultar" solo la
				esconde de esta lista, en este navegador.
			</p>

			<div className="tabla-scroll">
				<table className="tabla tabla-apilable" role="table">
					<caption>Usuarios registrados en el sistema</caption>
					<thead role="rowgroup">
						<tr role="row">
							<th scope="col" role="columnheader">Nombre</th>
							<th scope="col" role="columnheader">Email</th>
							<th scope="col" role="columnheader">Rol</th>
							<th scope="col" role="columnheader">Activo</th>
							<th scope="col" role="columnheader">Alta</th>
							<th scope="col" role="columnheader">Prueba</th>
							<th scope="col" role="columnheader"><span className="solo-lectores">Acciones</span></th>
						</tr>
					</thead>
					<tbody role="rowgroup">
						{visibles.map((u) => (
							<tr role="row" key={u.id}>
								<td role="cell" data-label="Nombre">
									{u.nombre} {u.apellido}
								</td>
								<td role="cell" data-label="Email">{u.email}</td>
								<td role="cell" data-label="Rol">
									<span className="pill">{nombreRol(u.rol)}</span>
								</td>
								<td role="cell" data-label="Activo">{u.activo ? 'sí' : 'no'}</td>
								<td role="cell" data-label="Alta">{new Date(u.fechaCreacion).toLocaleDateString('es-AR')}</td>
								<td role="cell" data-label="Prueba">
									<label className="filtro-check">
										<input
											type="checkbox"
											checked={u.esPrueba}
											disabled={u.rol === 'SUPERADMIN'}
											onChange={() => alternarPrueba(u)}
											aria-label={`Cuenta de prueba: ${u.nombre} ${u.apellido}`}
										/>
										{u.esPrueba ? 'sí' : 'no'}
									</label>
								</td>
								<td role="cell" className="tabla-acciones">
									<button
										className="boton-chico"
										onClick={() => alternarOculto(u.id)}
										aria-label={`${ocultos.has(u.id) ? 'Mostrar' : 'Ocultar'} a ${u.nombre} ${u.apellido}`}
									>
										{ocultos.has(u.id) ? 'Mostrar' : 'Ocultar'}
									</button>
								</td>
							</tr>
						))}
						{visibles.length === 0 && (
							<tr role="row">
								<td role="cell" colSpan={7} className="ayuda">
									{usuarios.length === 0 ? 'Todavía no hay usuarios.' : 'Todos los usuarios están ocultos.'}
								</td>
							</tr>
						)}
					</tbody>
				</table>
			</div>

			{modalAbierto && (
				<Modal
					title="Nuevo usuario"
					description="La persona entra con este email y contraseña. Pasale la contraseña por un canal privado y pedile que la cambie."
					onClose={cerrar}
					footer={
						<>
							<button className="boton-secundario" onClick={cerrar}>
								Cancelar
							</button>
							<button onClick={crear} disabled={!completo || !!errorPassword || noCoinciden || guardando}>
								{guardando ? 'Creando...' : form.rol !== 'CLIENTE' ? 'Crear personal' : 'Crear usuario'}
							</button>
						</>
					}
				>
					<div className="formulario-2col">
						<Field label="Nombre" required>
							<input value={form.nombre} maxLength={100} onChange={(e) => setForm({ ...form, nombre: e.target.value })} autoFocus />
						</Field>
						<Field label="Apellido" required>
							<input value={form.apellido} maxLength={100} onChange={(e) => setForm({ ...form, apellido: e.target.value })} />
						</Field>
					</div>
					<Field label="Email" required helpText="Con este email inicia sesión.">
						<input
							type="email"
							autoComplete="off"
							maxLength={150}
							value={form.email}
							onChange={(e) => setForm({ ...form, email: e.target.value })}
						/>
					</Field>
					<div className="formulario-2col">
						<Field label="DNI">
							<input value={form.dni} maxLength={20} onChange={(e) => setForm({ ...form, dni: e.target.value })} />
						</Field>
						<Field label="Teléfono">
							<input value={form.telefono} maxLength={30} onChange={(e) => setForm({ ...form, telefono: e.target.value })} />
						</Field>
					</div>
					<Field
						label="Rol"
						required
						helpText={
							{
								ADMIN: 'Un admin puede ver los datos de todos los usuarios, administrar la flota y crear otros admins.',
								OPERADOR: 'Operador de flota: mueve bicis, rebalancea estaciones y maneja el taller. No ve pagos ni cuentas.',
								FINANZAS: 'Finanzas: planes, cupones, pagos y reembolsos. No toca la flota.',
								AUDITOR: 'Auditor: solo lectura. Ve reportes, tablas, fichas y el registro de auditoría, y no cambia nada.',
								CLIENTE: 'Un cliente solo puede usar las bicis y ver su propia cuenta.',
								SUPERADMIN: '',
							}[form.rol]
						}
					>
						{/* Sin SUPERADMIN a proposito: el backend lo rechaza, solo lo crea el seeder. */}
						<select value={form.rol} onChange={(e) => setForm({ ...form, rol: e.target.value as Rol })}>
							<option value="CLIENTE">Cliente</option>
							<option value="ADMIN">Admin</option>
							<option value="OPERADOR">Operador de flota</option>
							<option value="FINANZAS">Finanzas</option>
							<option value="AUDITOR">Auditor (solo lectura)</option>
						</select>
					</Field>
					<div className="formulario-2col">
						<Field
							label="Contraseña"
							required
							helpText={form.rol !== 'CLIENTE' ? 'Mínimo 12 caracteres, con letras y números.' : 'Mínimo 8 caracteres.'}
						>
							<input
								type="password"
								autoComplete="new-password"
								value={form.password}
								onChange={(e) => setForm({ ...form, password: e.target.value })}
							/>
						</Field>
						<Field label="Repetir contraseña" required>
							<input
								type="password"
								autoComplete="new-password"
								value={form.confirmacion}
								onChange={(e) => setForm({ ...form, confirmacion: e.target.value })}
							/>
						</Field>
					</div>
					{errorPassword && <p className="error">{errorPassword}</p>}
					{noCoinciden && <p className="error">Las contraseñas no coinciden.</p>}
					{error && <p className="error">{error}</p>}
				</Modal>
			)}
		</section>
	);
}
