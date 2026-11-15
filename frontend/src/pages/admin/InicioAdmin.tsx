import '../../styles/reportes.css';
import { formatearEntero, formatearEspera, formatearMoneda } from '../../lib/formato';
import { useResumen } from '../../hooks/useResumen';
import { TarjetaIndicador } from '../../components/reportes/TarjetaIndicador';
import { ListaAlertas } from '../../components/reportes/ListaAlertas';
import { GraficoUsuariosEnViaje } from '../../components/reportes/GraficoUsuariosEnViaje';

/** Inicio del panel: cómo está el sistema ahora, qué cambió hoy y qué necesita atención. */
export function InicioAdmin() {
	const { resumen, error, recargar } = useResumen();

	if (!resumen) {
		return error ? (
			<p className="aviso aviso-alerta" role="alert">
				{error}
			</p>
		) : (
			<p className="texto-suave" aria-busy="true">
				Cargando el resumen…
			</p>
		);
	}

	const { ahora, hoyVsAyer: hoy, alertas, usuariosEnViaje24h } = resumen;
	const actualizado = new Date(resumen.generadoEn).toLocaleTimeString('es-AR', { hour: '2-digit', minute: '2-digit', hour12: false });
	const bicis = ahora.bicicletas;
	const docks = ahora.docks;

	return (
		<div className="inicio-admin">
			<div className="inicio-encabezado">
				<h2>Inicio</h2>
				<span className="texto-suave">Actualizado {actualizado} h</span>
				<button type="button" className="boton-secundario" onClick={() => void recargar()}>
					Actualizar
				</button>
			</div>
			{error && (
				<p className="aviso aviso-alerta" role="alert">
					{error} Se muestran los últimos datos.
				</p>
			)}

			<section aria-labelledby="inicio-atencion">
				<h3 id="inicio-atencion">Requiere atención</h3>
				<ListaAlertas alertas={alertas} />
			</section>

			<section aria-labelledby="inicio-ahora">
				<h3 id="inicio-ahora">Ahora</h3>
				<div className="indicadores">
					<TarjetaIndicador titulo="Viajes en curso" valor={formatearEntero(ahora.viajesEnCurso)} />
					<TarjetaIndicador
						titulo="Bicicletas"
						valor={`${formatearEntero(bicis.DISPONIBLE ?? 0)} disponibles`}
						detalle={`${bicis.EN_VIAJE ?? 0} en viaje · ${bicis.EN_REPARACION ?? 0} en reparación · ${bicis.DESACTIVADA ?? 0} desactivadas`}
						to="/admin/flota"
					/>
					<TarjetaIndicador
						titulo="Docks"
						valor={`${formatearEntero(docks.LIBRE ?? 0)} libres`}
						detalle={`${docks.OCUPADO ?? 0} ocupados · ${docks.FUERA_SERVICIO ?? 0} fuera de servicio`}
						to="/admin/estaciones"
						atencion={(docks.FUERA_SERVICIO ?? 0) > 0}
					/>
					<TarjetaIndicador titulo="Suscripciones vigentes" valor={formatearEntero(ahora.suscripcionesVigentes)} />
					<TarjetaIndicador
						titulo="Tickets esperando"
						valor={formatearEntero(ahora.ticketsEsperando.cantidad)}
						detalle={
							ahora.ticketsEsperando.cantidad > 0
								? `El más viejo hace ${formatearEspera(ahora.ticketsEsperando.minutosMasViejo)}`
								: 'Ninguno sin tomar'
						}
						to="/tickets"
						atencion={ahora.ticketsEsperando.cantidad > 0}
					/>
					<TarjetaIndicador
						titulo="Pagos pendientes"
						valor={formatearEntero(ahora.pagosPendientes.cantidad)}
						detalle={
							ahora.pagosPendientes.cantidad > 0
								? `${formatearMoneda(ahora.pagosPendientes.monto)} · el más viejo hace ${formatearEspera(ahora.pagosPendientes.minutosMasViejo)}`
								: 'Ninguno'
						}
					/>
					<TarjetaIndicador
						titulo="Cuentas bloqueadas"
						valor={formatearEntero(ahora.cuentasBloqueadas)}
						to="/admin/usuarios"
					/>
				</div>
			</section>

			<section aria-labelledby="inicio-hoy">
				<h3 id="inicio-hoy">Hoy contra ayer</h3>
				<p className="texto-suave">Desde las 00:00 hasta ahora, contra el mismo tramo de ayer.</p>
				<div className="indicadores">
					<TarjetaIndicador titulo="Viajes iniciados" valor={formatearEntero(hoy.viajes.valor ?? 0)} comparacion={hoy.viajes} />
					<TarjetaIndicador
						titulo="Recaudación"
						valor={formatearMoneda(hoy.recaudacion.valor ?? 0)}
						comparacion={hoy.recaudacion}
						detalle={`${formatearMoneda(hoy.recaudacionMembresias.valor ?? 0)} en membresías · ${formatearMoneda(hoy.recaudacionTiempoExtra.valor ?? 0)} en tiempo extra`}
					/>
					<TarjetaIndicador titulo="Usuarios nuevos" valor={formatearEntero(hoy.usuariosNuevos.valor ?? 0)} comparacion={hoy.usuariosNuevos} />
					<TarjetaIndicador
						titulo="Suscripciones nuevas"
						valor={formatearEntero(hoy.suscripcionesNuevas.valor ?? 0)}
						comparacion={hoy.suscripcionesNuevas}
					/>
					<TarjetaIndicador titulo="Tickets creados" valor={formatearEntero(hoy.ticketsCreados.valor ?? 0)} comparacion={hoy.ticketsCreados} />
				</div>
			</section>

			<section aria-labelledby="inicio-grafico">
				<h3 id="inicio-grafico">Usuarios en viaje, últimas 24 horas</h3>
				<GraficoUsuariosEnViaje puntos={usuariosEnViaje24h} />
			</section>
		</div>
	);
}
