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

function Semaforo({ ok, children }: { ok: boolean; children: React.ReactNode }) {
	return <span className={`pill ${ok ? 'pill-disponible' : 'pill-en_reparacion'}`}>{children}</span>;
}

const NOMBRES_CONTADOR: Record<string, string> = {
	usuarios: 'Usuarios',
	bicicletas: 'Bicicletas',
	viajesTotales: 'Viajes totales',
	viajesEnCurso: 'Viajes en curso',
	pagosPendientes: 'Pagos pendientes',
};

/** Estado del sistema: si la base, la cola de mensajes y la pasarela están bien, y qué tareas automáticas corrieron. */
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
			setAviso(`Listo: ${r.vencidas} suscripciones vencidas y ${r.avisosPrevios} avisos enviados.`);
			recargar();
		} catch (e) {
			setFallo(mensajeDe(e));
		}
	}

	return (
		<section className="tarjeta">
			<div className="tarjeta-encabezado">
				<div>
					<h2>Estado del sistema</h2>
					<p className="ayuda">Si las piezas de las que depende la app responden, y qué tareas automáticas corrieron.</p>
				</div>
				<button className="boton-secundario" onClick={recargar}>
					Actualizar
				</button>
			</div>
			<Estado cargando={cargando && !datos} error={error} />
			{aviso && <p className="aviso aviso-ok">{aviso}</p>}
			{fallo && <p className="error">{fallo}</p>}
			{datos && (
				<div className="panel-vista">
					<h3>Servicios</h3>
					<ul className="lista-simple">
						<li>
							<Semaforo ok={datos.baseDeDatos.ok}>{datos.baseDeDatos.ok ? 'Base de datos OK' : 'Base de datos caída'}</Semaforo>{' '}
							{datos.baseDeDatos.producto} {datos.baseDeDatos.latenciaMs !== undefined && `· ${datos.baseDeDatos.latenciaMs} ms`}
							{datos.baseDeDatos.error && <span className="error"> {datos.baseDeDatos.error}</span>}
						</li>
						<li>
							<Semaforo ok={datos.colaMensajes.ok}>{datos.colaMensajes.ok ? 'ActiveMQ OK' : 'ActiveMQ caído'}</Semaforo>{' '}
							Cola de tickets y chat {datos.colaMensajes.latenciaMs !== undefined && `· ${datos.colaMensajes.latenciaMs} ms`}
							{datos.colaMensajes.error && <span className="error"> {datos.colaMensajes.error}</span>}
						</li>
						<li>
							<Semaforo ok={datos.pasarelaPagos.modo === 'MERCADO_PAGO'}>
								{datos.pasarelaPagos.modo === 'MERCADO_PAGO' ? 'Mercado Pago' : 'Pagos simulados'}
							</Semaforo>{' '}
							{datos.pasarelaPagos.modo === 'SIMULADA' && 'Sin MP_ACCESS_TOKEN: los pagos se confirman a mano. '}
							Webhooks con error en las últimas 24 h: <strong>{datos.pasarelaPagos.webhooksConErrorUltimas24h}</strong>
						</li>
					</ul>

					<h3>Tareas automáticas</h3>
					<p>
						<strong>Vencimiento de suscripciones</strong> (cada hora):{' '}
						{datos.vencimientos.ejecutada
							? `última pasada ${fechaHora(datos.vencimientos.ejecutadaEn)} — ${datos.vencimientos.vencidas} vencidas, ${datos.vencimientos.avisosPrevios} avisos.`
							: 'todavía no corrió desde que arrancó la app.'}{' '}
						{esAdmin && (
							<button className="boton-chico" onClick={ejecutarVencimientos}>
								Ejecutar ahora
							</button>
						)}
					</p>

					<h3>En números</h3>
					<ul className="lista-simple">
						{Object.entries(datos.contadores).map(([k, v]) => (
							<li key={k}>
								{NOMBRES_CONTADOR[k] ?? k}: <strong>{v}</strong>
							</li>
						))}
					</ul>

					<h3>Servidor</h3>
					<p className="ayuda">
						Encendido hace {duracion(datos.uptimeSegundos)} · Java {datos.java} · memoria {datos.memoria.usadaMb} de{' '}
						{datos.memoria.maximaMb} MB · hora del servidor {fechaHora(datos.ahora)} ({datos.zona})
					</p>
				</div>
			)}
		</section>
	);
}
