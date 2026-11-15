import { useEffect, useState, type FormEvent } from 'react';
import '../styles/admin-tema.css';
import { NavLink, Outlet, useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { tieneRol } from '../lib/roles';
import type { Rol } from '../types/dto';

export interface AdminContexto {
	/** Se incrementa para forzar un refetch en las secciones que dependen de listas de otras. */
	refrescarSenal: number;
	notificarCambio: () => void;
}

interface Seccion {
	to: string;
	end?: boolean;
	label: string;
	desc: string;
	/** Rol minimo para ver la seccion en el menu. El backend igual lo exige en cada endpoint. */
	rol: Rol;
}

/**
 * Las secciones agrupadas por lo que administran, y dentro de cada grupo
 * en el orden en que se usan de verdad.
 *
 * Antes eran una lista plana en el orden en que se fueron programando, y el
 * salto de "Movimientos" a "Membresías" a "Generar QR" no lo explicaba nada.
 * Los QR son stickers que se pegan en las bicis, asi que pertenecen a Flota y
 * no a un cajon de herramientas sueltas; Membresías queda sola porque es el
 * unico rubro comercial, y eso es informacion, no un hueco a rellenar.
 *
 * Cada seccion declara el rol minimo que la ve: un operador no tiene por que ver
 * pagos, ni finanzas la flota. Es solo el menu; la seguridad real esta en la API.
 */
const GRUPOS: { titulo: string; secciones: Seccion[] }[] = [
	{
		titulo: 'Información',
		secciones: [
			{ to: '/admin', end: true, label: 'Inicio', desc: 'Cómo está el sistema ahora', rol: 'AUDITOR' },
			{ to: '/admin/reportes', label: 'Reportes', desc: 'Operación, ventas, soporte', rol: 'AUDITOR' },
			{ to: 'datos', label: 'Datos', desc: 'Viajes, suscripciones y pagos', rol: 'AUDITOR' },
			{ to: 'auditoria', label: 'Auditoría', desc: 'Quién hizo qué', rol: 'AUDITOR' },
			{ to: 'sistema', label: 'Sistema', desc: 'Estado de la app y sus servicios', rol: 'AUDITOR' },
		],
	},
	{
		titulo: 'Infraestructura',
		secciones: [
			{ to: 'estaciones', label: 'Estaciones', desc: 'Altas, anclajes y bajas', rol: 'ADMIN' },
			{ to: 'almacenes', label: 'Almacenes', desc: 'Depósitos de la flota', rol: 'ADMIN' },
		],
	},
	{
		titulo: 'Flota',
		secciones: [
			{ to: 'flota', label: 'Bicicletas', desc: 'Estado y ubicación', rol: 'ADMIN' },
			{ to: 'operacion', label: 'Operación', desc: 'Rebalanceo, taller, inconsistencias', rol: 'OPERADOR' },
			{ to: 'movimientos', label: 'Movimientos', desc: 'Traslados en lote', rol: 'OPERADOR' },
			{ to: 'qr', label: 'Generar QR', desc: 'Stickers para las bicis', rol: 'ADMIN' },
		],
	},
	{
		titulo: 'Comercial',
		secciones: [
			{ to: 'membresias', label: 'Membresías', desc: 'Planes que se ofrecen', rol: 'FINANZAS' },
			{ to: 'cupones', label: 'Cupones', desc: 'Descuentos y códigos', rol: 'FINANZAS' },
			{ to: 'pagos', label: 'Pagos', desc: 'Cobros, reembolsos, conciliación', rol: 'FINANZAS' },
		],
	},
	{
		titulo: 'Cuentas',
		secciones: [{ to: 'usuarios', label: 'Usuarios', desc: 'Altas de clientes y personal', rol: 'ADMIN' }],
	},
];

/** Buscador global: lleva a la pantalla de resultados, que busca en usuarios, bicis, pagos, viajes, planes... */
function Buscador() {
	const [q, setQ] = useState('');
	const navigate = useNavigate();

	function buscar(e: FormEvent) {
		e.preventDefault();
		if (q.trim().length >= 2) navigate(`/admin/buscar?q=${encodeURIComponent(q.trim())}`);
	}

	return (
		<form className="buscador-global" role="search" onSubmit={buscar}>
			<label className="solo-lectores" htmlFor="buscador-admin">
				Buscar en el panel
			</label>
			<input
				id="buscador-admin"
				type="search"
				value={q}
				onChange={(e) => setQ(e.target.value)}
				placeholder="Buscar usuario, bici, pago, viaje…"
			/>
			<button type="submit">Buscar</button>
		</form>
	);
}

/**
 * Layout del panel: una seccion por ruta, en vez de las cinco apiladas en una pagina.
 * Solo se monta y consulta la seccion visible.
 */
export function AdminPage() {
	const [refrescarSenal, setRefrescarSenal] = useState(0);
	const notificarCambio = () => setRefrescarSenal((n) => n + 1);
	const contexto: AdminContexto = { refrescarSenal, notificarCambio };
	const { usuario } = useAuth();

	// Engancha el tema oscuro del panel (admin-tema.css), tambien para los modales que se montan fuera de el.
	useEffect(() => {
		document.documentElement.dataset.panel = 'admin';
		return () => {
			delete document.documentElement.dataset.panel;
		};
	}, []);

	const grupos = GRUPOS.map((g) => ({
		...g,
		secciones: g.secciones.filter((s) => usuario && tieneRol(usuario.rol, s.rol)),
	})).filter((g) => g.secciones.length > 0);

	return (
		<div className="contenido admin-layout">
			<header className="encabezado-pagina admin-titulo">
				<h1>Panel de administración</h1>
			</header>

			<nav className="admin-sidebar" aria-label="Secciones del panel">
				{grupos.map((g) => (
					<section key={g.titulo} className="admin-sidebar-grupo">
						{/* aria-labelledby y no aria-label: el titulo del grupo ya esta
						    escrito, y asi el lector de pantalla anuncia el mismo texto
						    que se ve en pantalla. */}
						<h2 id={`grupo-${g.titulo}`} className="admin-sidebar-titulo">
							{g.titulo}
						</h2>
						<ul aria-labelledby={`grupo-${g.titulo}`}>
							{g.secciones.map((s) => (
								<li key={s.to}>
									<NavLink to={s.to} end={s.end}>
										<span className="admin-sidebar-label">{s.label}</span>
										<span className="admin-sidebar-desc">{s.desc}</span>
									</NavLink>
								</li>
							))}
						</ul>
					</section>
				))}
			</nav>

			<div className="admin-panel">
				<Buscador />
				<Outlet context={contexto} />
			</div>
		</div>
	);
}
