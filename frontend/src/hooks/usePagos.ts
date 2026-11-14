import { useCallback, useEffect, useRef, useState } from 'react';
import { pagosApi } from '../api/pagos';
import { ApiError } from '../api/client';
import { irAlCheckout, obtenerPasarela } from './usePasarela';
import type { PagoResponse } from '../types/dto';

/**
 * Pagos del usuario con las acciones de pagar y rechazar.
 * Vive en un hook para que "Mi cuenta" pueda recargarlo cuando otra sección
 * (contratar una suscripción) genera un pago nuevo.
 */
export function usePagos() {
	const [pagos, setPagos] = useState<PagoResponse[]>([]);
	const [error, setError] = useState<string | null>(null);
	/** Pago sobre el que hay una accion en curso: sus botones quedan deshabilitados. */
	const [procesando, setProcesando] = useState<number | null>(null);
	// Mismo motivo que en useSuscripcion: el doble clic llega antes del re-render.
	const enCurso = useRef(false);

	const recargar = useCallback(() => {
		return pagosApi.listarPropios().then(setPagos);
	}, []);

	useEffect(() => {
		recargar();
	}, [recargar]);

	/**
	 * Con Mercado Pago: va al checkout (y la app se va de la pagina). Sin credenciales
	 * (modo simulado): confirma directo, como si la pasarela hubiera aprobado.
	 * Devuelve true si el pago quedo resuelto aca mismo (modo simulado).
	 */
	const pagar = useCallback(
		async (id: number): Promise<boolean> => {
			if (enCurso.current) return false;
			enCurso.current = true;
			setError(null);
			setProcesando(id);
			let redirigiendo = false;
			try {
				if ((await obtenerPasarela()) === 'MERCADO_PAGO') {
					redirigiendo = true;
					await irAlCheckout(id);
					return false;
				}
				await pagosApi.confirmar(id, { referenciaPasarela: `SIM-${Date.now()}` });
				await recargar();
				return true;
			} catch (err) {
				redirigiendo = false;
				setError(err instanceof ApiError ? err.message : 'no se pudo iniciar el pago');
				return false;
			} finally {
				if (!redirigiendo) {
					enCurso.current = false;
					setProcesando(null);
				}
			}
		},
		[recargar],
	);

	const rechazar = useCallback(
		async (id: number) => {
			if (enCurso.current) return;
			enCurso.current = true;
			setError(null);
			setProcesando(id);
			try {
				await pagosApi.rechazar(id);
				await recargar();
			} catch (err) {
				setError(err instanceof ApiError ? err.message : 'no se pudo rechazar el pago');
			} finally {
				enCurso.current = false;
				setProcesando(null);
			}
		},
		[recargar],
	);

	return { pagos, error, procesando, recargar, pagar, rechazar };
}
