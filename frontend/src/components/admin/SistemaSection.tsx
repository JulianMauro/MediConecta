import { useState } from 'react';
import { adminConsultaApi } from '../../api/adminConsulta';
import { useAuth } from '../../context/AuthContext';
import { tieneRol } from '../../lib/roles';
import { Estado, fechaHora, mensajeDe, useCarga } from './comun';

function duracion(segundos: number): string {
	const d = Math.floor(segundos / 86_400);
	const h = Math.floor((segundos % 86_400) / 3_600);
	const m = Math.floor((segundos % 3_600) / 60);
	return d > 0 ? `${d} d ${h} h` : h > 0 ? `${h} h ${m} min` : `${m} min`;
}

type Nivel = 'ok' | 'aviso' | 'error';

interface TarjetaProps {
	titulo: string;
	explicacion: string;
	nivel: Nivel;
	estado: string;
	detalle?: string;
}

/** Un servicio: qué es, en una frase, y si está funcionando. */
function TarjetaServicio({ titulo, explicacion, nivel, estado, detalle }: TarjetaProps) {
	return (
		<article className={`sistema-servicio sistema-${nivel}`}>
			<h3>{titulo}</h3>
			<p className="sistema-estado">
				<span className="sistema-punto" aria-hidden="true" />
				{estado}
			</p>
			<p className="sistema-explicacion">{explicacion}</p>
			{detalle && <p className="sistema-detalle">{detalle}</p>}
		</article>
	);
}

const CIFRAS: { clave: string; etiqueta: string }[] = [
	{ clave: 'usuarios', etiqueta: 'Usuarios registrados' },
	{ clave: 'bicicletas', etiqueta: 'Bicicletas' },
	{ clave: 'viajesEnCurso', etiqueta: 'Viajes en curso ahora' },
	{ clave: 'viajesTotales', etiqueta: 'Viajes en total' },
	{ clave: 'pagosPendientes', etiqueta: 'Pagos sin cobrar' },
];

/**
 * Estado del sistema: para saber de un vistazo si la app funciona. Arriba, una sola respuesta
 * ("todo bien" o "hay un problema"); abajo, de qué depende y qué tareas automáticas corrieron.
 */
export function SistemaSection() {
	const { datos, cargando, error, recargar } = useCarga(() => adminConsultaApi.sistema(), []);
	const { usuario } = useAuth();
	const esAdmin = usuario ? tieneRol(usuario.rol, 'ADMIN') : false;
	const [aviso, setAviso] = useState<string | null>(null);
	const [fallo, setFallo] = useState<string | null>(null);

	async function ejecutarVencimientos() {
		setFallo(null);
		try {
			const r = await adminConsultaApi.ejecutarVencimientos();
			setAviso(
				r.vencidas === 0 && r.avisosPrevios === 0
					? 'Revisé los planes: no había nada para vencer ni para avisar.'
					: `Listo: ${r.vencidas} plan(es) pasaron a vencidos y se avisó a ${r.avisosPrevios} cliente(s) que su plan está por vencer.`,
			);
			recargar();
		} catch (e) {
			setFallo(mensajeDe(e));
		}
	}

	const caidos = datos ? [!datos.baseDeDatos.ok && 'la base de datos', !datos.colaMensajes.ok && 'la mensajería'].filter(Boolean) : [];
	const hayProblema = caidos.length > 0;
	const webhooksConError = datos?.pasarelaPagos.webhooksConErrorUltimas24h ?? 0;

	return (
		<section className="tarjeta">
			<div className="tarjeta-encabezado">
				<div>
					<h2>Estado del sistema</h2>
					<p className="ayuda">Para saber de un vistazo si la app está funcionando bien.</p>
				</div>
				<button className="boton-secundario" onClick={recargar}>
					Actualizar
				</button>
			</div>

			<Estado cargando={cargando && !datos} error={error} />
			{aviso && <p className="aviso aviso-ok">{aviso}</p>}
			{fallo && <p className="error">{fallo}</p>}

			{datos && (
				<div className="sistema">
					<div className={`sistema-banner ${hayProblema ? 'sistema-error' : 'sistema-ok'}`} role="status">
						<span className="sistema-punto sistema-punto-grande" aria-hidden="true" />
						<div>
							<strong>{hayProblema ? 'Hay un problema' : 'Todo funciona bien'}</strong>
							<p>
								{hayProblema
									? `No responde ${caidos.join(' ni ')}. Mirá las tarjetas de abajo.`
									: 'La base de datos y la mensajería responden. Los clientes pueden usar la app con normalidad.'}
							</p>
						</div>
					</div>

					<h3 className="sistema-titulo">De qué depende la app</h3>
					<div className="sistema-grilla">
						<TarjetaServicio
							titulo="Base de datos"
							explicacion="Donde se guardan los usuarios, viajes, pagos y bicis. Si falla, la app no anda."
							nivel={datos.baseDeDatos.ok ? 'ok' : 'error'}
							estado={datos.baseDeDatos.ok ? 'Funcionando' : 'No responde'}
							detalle={datos.baseDeDatos.error}
						/>
						<TarjetaServicio
							titulo="Mensajería"
							explicacion="Lleva los tickets de soporte y el chat entre el cliente y el admin. Si falla, el soporte deja de recibir mensajes."
							nivel={datos.colaMensajes.ok ? 'ok' : 'error'}
							estado={datos.colaMensajes.ok ? 'Funcionando' : 'No responde'}
							detalle={datos.colaMensajes.error}
						/>
						<TarjetaServicio
							titulo="Cobros"
							explicacion={
								datos.pasarelaPagos.modo === 'MERCADO_PAGO'
									? 'Los clientes pagan con Mercado Pago y el pago se confirma solo.'
									: 'La app está en modo prueba: no cobra plata de verdad y los pagos se confirman a mano. Es lo normal mientras no se configure Mercado Pago.'
							}
							nivel={datos.pasarelaPagos.modo === 'MERCADO_PAGO' ? (webhooksConError > 0 ? 'aviso' : 'ok') : 'aviso'}
							estado={datos.pasarelaPagos.modo === 'MERCADO_PAGO' ? 'Mercado Pago activo' : 'Modo prueba'}
							detalle={
								datos.pasarelaPagos.modo === 'MERCADO_PAGO' && webhooksConError > 0
									? `${webhooksConError} aviso(s) de Mercado Pago fallaron en las últimas 24 h. Revisalos en Pagos › Webhooks.`
									: undefined
							}
						/>
					</div>

					<h3 className="sistema-titulo">Tarea automática</h3>
					<article className="sistema-tarea">
						<div>
							<h4>Vencimiento de planes</h4>
							<p className="sistema-explicacion">
								Cada hora la app revisa los planes: los que ya terminaron pasan a “vencido” y a los que les quedan pocos
								días se les avisa por notificación.
							</p>
							<p className="sistema-detalle">
								{datos.vencimientos.ejecutada
									? `Última revisión: ${fechaHora(datos.vencimientos.ejecutadaEn)}. Venció ${datos.vencimientos.vencidas} plan(es) y avisó a ${datos.vencimientos.avisosPrevios} cliente(s).`
									: 'Todavía no hizo ninguna revisión desde que se encendió la app.'}
							</p>
						</div>
						{esAdmin && (
							<button onClick={ejecutarVencimientos}>Revisar ahora</button>
						)}
					</article>

					<h3 className="sistema-titulo">En números</h3>
					<div className="sistema-cifras">
						{CIFRAS.map((c) => (
							<div key={c.clave} className="sistema-cifra">
								<strong>{datos.contadores[c.clave] ?? 0}</strong>
								<span>{c.etiqueta}</span>
							</div>
						))}
					</div>

					<details className="sistema-tecnico">
						<summary>Detalles técnicos</summary>
						<ul className="lista-simple">
							<li>Encendida hace {duracion(datos.uptimeSegundos)}</li>
							<li>Base de datos: {datos.baseDeDatos.producto ?? '—'}{datos.baseDeDatos.latenciaMs !== undefined && ` (responde en ${datos.baseDeDatos.latenciaMs} ms)`}</li>
							<li>Mensajería: {datos.colaMensajes.latenciaMs !== undefined ? `responde en ${datos.colaMensajes.latenciaMs} ms` : '—'}</li>
							<li>Memoria usada: {datos.memoria.usadaMb} de {datos.memoria.maximaMb} MB</li>
							<li>Java {datos.java}</li>
							<li>Hora del servidor: {fechaHora(datos.ahora)} ({datos.zona})</li>
						</ul>
					</details>
				</div>
			)}
		</section>
	);
}
