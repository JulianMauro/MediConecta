import { useCallback, useEffect, useRef, useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { pagosApi } from '../api/pagos';
import { ApiError } from '../api/client';
import { irAlCheckout } from '../hooks/usePasarela';
import type { SincronizacionPagoResponse } from '../types/dto';

/*
 * Si MP dice "en proceso" (pago en efectivo, tarjeta en revision) se vuelve a
 * preguntar unas veces: muchas tarjetas se acreditan en segundos. Despues de eso
 * queda el webhook, que lo confirma solo cuando llegue.
 */
const REINTENTOS = 5;
const ESPERA_MS = 3000;

type Resultado =
	| { tipo: 'cargando' }
	| { tipo: 'aprobado'; datos: SincronizacionPagoResponse }
	| { tipo: 'en-proceso'; datos: SincronizacionPagoResponse }
	| { tipo: 'rechazado'; datos: SincronizacionPagoResponse }
	| { tipo: 'sin-pagar'; datos: SincronizacionPagoResponse }
	| { tipo: 'error'; mensaje: string };

/**
 * A donde vuelve Mercado Pago despues del checkout (back_urls).
 *
 * Los query params que agrega MP (status, payment_id...) NO se usan para decidir
 * nada: cualquiera puede escribir ?status=approved en la barra. Solo se toma el id de
 * nuestro pago y se le pregunta al backend, que a su vez le pregunta a la API de MP.
 */
export function PagoResultadoPage() {
	const [params] = useSearchParams();
	const navigate = useNavigate();
	const pagoId = Number(params.get('pago'));
	const [resultado, setResultado] = useState<Resultado>({ tipo: 'cargando' });
	const [reintentando, setReintentando] = useState(false);
	const montado = useRef(true);

	const consultar = useCallback(async (intento: number) => {
		try {
			const datos = await pagosApi.sincronizar(pagoId);
			if (!montado.current) return;
			const estadoMp = datos.estadoMercadoPago;
			if (datos.pago.estado === 'PAGADO') {
				setResultado({ tipo: 'aprobado', datos });
			} else if (estadoMp === 'pending' || estadoMp === 'in_process' || estadoMp === 'authorized') {
				setResultado({ tipo: 'en-proceso', datos });
				if (intento < REINTENTOS) {
					setTimeout(() => montado.current && consultar(intento + 1), ESPERA_MS);
				}
			} else if (estadoMp === 'rejected' || estadoMp === 'cancelled') {
				setResultado({ tipo: 'rechazado', datos });
			} else if (estadoMp === 'approved') {
				// Aprobado en MP pero el pago no quedo PAGADO: monto distinto o pago anulado.
				// El backend lo dejo registrado para revisarlo a mano.
				setResultado({ tipo: 'error', mensaje: 'Mercado Pago aprobó el pago pero no lo pudimos acreditar. Abrí un ticket de soporte.' });
			} else {
				setResultado({ tipo: 'sin-pagar', datos });
			}
		} catch (err) {
			if (!montado.current) return;
			setResultado({
				tipo: 'error',
				mensaje: err instanceof ApiError ? err.message : 'No pudimos consultar el estado del pago.',
			});
		}
	}, [pagoId]);

	useEffect(() => {
		montado.current = true;
		if (!Number.isInteger(pagoId) || pagoId <= 0) {
			setResultado({ tipo: 'error', mensaje: 'El enlace de retorno no trae un pago válido.' });
		} else {
			consultar(1);
		}
		return () => {
			montado.current = false;
		};
	}, [pagoId, consultar]);

	const reintentar = async () => {
		setReintentando(true);
		try {
			await irAlCheckout(pagoId);
		} catch (err) {
			setReintentando(false);
			setResultado({
				tipo: 'error',
				mensaje: err instanceof ApiError ? err.message : 'No se pudo volver a Mercado Pago.',
			});
		}
	};

	const concepto =
		'datos' in resultado && resultado.datos.pago.concepto === 'MEMBRESIA' ? 'tu plan' : 'el cargo por tiempo extra';

	return (
		<div className="contenido">
			<header className="encabezado-pagina">
				<h1>Resultado del pago</h1>
				{'datos' in resultado && <p className="bajada">Pago #{resultado.datos.pago.id} por ${resultado.datos.pago.monto}</p>}
			</header>

			<section className="tarjeta" aria-live="polite">
				{resultado.tipo === 'cargando' && <p className="centrado">Consultando a Mercado Pago…</p>}

				{resultado.tipo === 'aprobado' && (
					<>
						<p className="aviso aviso-ok">
							¡Listo! Pagaste {concepto}.
							{resultado.datos.pago.concepto === 'MEMBRESIA' && ' Ya podés sacar una bici.'}
						</p>
						<button type="button" onClick={() => navigate('/')}>
							Ir a desbloquear una bici
						</button>
					</>
				)}

				{resultado.tipo === 'en-proceso' && (
					<p className="aviso">
						Mercado Pago todavía está procesando el pago. Apenas se acredite se activa solo — no hace falta pagar de
						nuevo. Podés seguir el estado en <Link to="/cuenta#pagos">Mi cuenta</Link>.
					</p>
				)}

				{resultado.tipo === 'rechazado' && (
					<>
						<p className="aviso aviso-alerta">
							El pago fue rechazado{motivoRechazo(resultado.datos.detalleMercadoPago)}. No se te cobró nada. Podés
							intentar con otro medio de pago.
						</p>
						<button type="button" onClick={reintentar} disabled={reintentando}>
							{reintentando ? 'Abriendo Mercado Pago…' : 'Intentar de nuevo'}
						</button>
					</>
				)}

				{resultado.tipo === 'sin-pagar' && (
					<>
						<p className="aviso">No se completó el pago. Sigue pendiente: podés pagarlo cuando quieras.</p>
						<button type="button" onClick={reintentar} disabled={reintentando}>
							{reintentando ? 'Abriendo Mercado Pago…' : 'Pagar ahora'}
						</button>
					</>
				)}

				{resultado.tipo === 'error' && <p className="aviso aviso-alerta">{resultado.mensaje}</p>}

				<p className="ayuda">
					<Link to="/cuenta#pagos">Ver mis pagos</Link>
				</p>
			</section>
		</div>
	);
}

/** Los status_detail mas comunes de MP, en criollo. */
function motivoRechazo(detalle: string | null): string {
	switch (detalle) {
		case 'cc_rejected_insufficient_amount':
			return ' por fondos insuficientes';
		case 'cc_rejected_bad_filled_security_code':
			return ' porque el código de seguridad no es correcto';
		case 'cc_rejected_bad_filled_date':
			return ' porque la fecha de vencimiento no es correcta';
		case 'cc_rejected_bad_filled_other':
			return ' porque algún dato de la tarjeta no es correcto';
		case 'cc_rejected_call_for_authorize':
			return ': tenés que autorizarlo con el banco emisor';
		case 'cc_rejected_high_risk':
			return ' por seguridad';
		default:
			return '';
	}
}
