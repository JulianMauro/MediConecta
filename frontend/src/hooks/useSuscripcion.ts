import { useCallback, useEffect, useRef, useState } from 'react';
import { membresiasApi, suscripcionesApi } from '../api/membresias';
import { pagosApi } from '../api/pagos';
import { ApiError } from '../api/client';
import { irAlCheckout, obtenerPasarela } from './usePasarela';
import type { MembresiaResponse, PagoResponse, SuscripcionResponse } from '../types/dto';

/**
 * Estado de planes y suscripciones del usuario, con las acciones de contratar y cancelar.
 * Vive en un hook porque lo consumen dos pantallas distintas (Planes y Mi cuenta):
 * la logica de negocio no se duplica, solo cambia como se presenta.
 */
export function useSuscripcion() {
	const [membresias, setMembresias] = useState<MembresiaResponse[]>([]);
	const [suscripciones, setSuscripciones] = useState<SuscripcionResponse[]>([]);
	const [pagoPendiente, setPagoPendiente] = useState<PagoResponse | null>(null);
	const [cargando, setCargando] = useState(true);
	// Momento contra el que se mira si un plan sigue vigente. Se fija al traer las
	// suscripciones (no en cada render: Date.now() durante el render no es puro).
	const [ahora, setAhora] = useState(() => Date.now());
	const [mensaje, setMensaje] = useState<string | null>(null);
	const [error, setError] = useState<string | null>(null);
	const [contratando, setContratando] = useState<number | null>(null);
	/*
	 * El estado "contratando" no alcanza para frenar el doble clic: setState no es
	 * inmediato, y dos clics seguidos llegan antes del re-render que deshabilita el
	 * boton. El ref si cambia en el acto. (El backend igual devuelve el mismo pago si
	 * se repite, esto evita el request de mas.)
	 */
	const enCurso = useRef(false);

	const recargar = useCallback(() => {
		return Promise.all([membresiasApi.listar(), suscripcionesApi.listarPropias(), pagosApi.listarPropios()])
			.then(([lista, propias, pagos]) => {
				setMembresias(lista.filter((m) => m.activa));
				setSuscripciones(propias);
				setAhora(Date.now());
				setPagoPendiente(pagos.find((p) => p.concepto === 'MEMBRESIA' && p.estado === 'PENDIENTE') ?? null);
			})
			.finally(() => setCargando(false));
	}, []);

	useEffect(() => {
		recargar();
	}, [recargar]);

	const planVigente =
		suscripciones.find((s) => s.estado === 'ACTIVA' && (!s.fechaFin || new Date(s.fechaFin).getTime() > ahora)) ?? null;

	const contratar = useCallback(
		async (membresiaId: number, cuponCodigo?: string) => {
			if (enCurso.current) return;
			enCurso.current = true;
			setError(null);
			setMensaje(null);
			setContratando(membresiaId);
			let redirigiendo = false;
			try {
				const pago = await suscripcionesApi.contratar({ membresiaId, cuponCodigo: cuponCodigo?.trim() || undefined });
				if (pago.estado === 'PAGADO') {
					// Un cupón del 100 % no tiene nada que cobrar: el plan arranca en el acto.
					setMensaje('¡Listo! Tu plan ya está activo.');
					await recargar();
					return;
				}
				if ((await obtenerPasarela()) === 'MERCADO_PAGO') {
					setMensaje('Te llevamos a Mercado Pago para pagar el plan…');
					redirigiendo = true;
					// Los botones quedan deshabilitados hasta que el navegador sale de la pagina.
					await irAlCheckout(pago.id);
					return;
				}
				setMensaje(`Se generó el pago #${pago.id} por $${pago.monto}. Confirmalo en "Pagos" para poder sacar una bici.`);
				await recargar();
			} catch (err) {
				redirigiendo = false;
				setError(err instanceof ApiError ? err.message : 'no se pudo contratar');
				// Puede que el pago se haya creado y fallara solo el checkout: que se vea.
				await recargar().catch(() => undefined);
			} finally {
				if (!redirigiendo) {
					enCurso.current = false;
					setContratando(null);
				}
			}
		},
		[recargar],
	);

	const cancelar = useCallback(
		async (id: number) => {
			setError(null);
			setMensaje(null);
			try {
				await suscripcionesApi.cancelar(id);
				await recargar();
			} catch (err) {
				setError(err instanceof ApiError ? err.message : 'no se pudo cancelar');
			}
		},
		[recargar],
	);

	return {
		membresias,
		suscripciones,
		planVigente,
		pagoPendiente,
		cargando,
		mensaje,
		error,
		contratando,
		contratar,
		cancelar,
		recargar,
	};
}
