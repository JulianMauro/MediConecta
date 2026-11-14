import { useEffect, useState } from 'react';
import { pagosApi } from '../api/pagos';
import type { ProveedorPasarela } from '../types/dto';

/*
 * Se pide una sola vez por carga de la app: es configuracion del backend, no cambia
 * mientras la persona navega. Si falla, se borra para reintentar la proxima vez.
 */
let pedido: Promise<ProveedorPasarela> | null = null;

export function obtenerPasarela(): Promise<ProveedorPasarela> {
	if (!pedido) {
		pedido = pagosApi
			.pasarela()
			.then((r) => r.proveedor)
			.catch((err) => {
				pedido = null;
				throw err;
			});
	}
	return pedido;
}

/**
 * Crea el checkout de Mercado Pago y saca a la persona de la app hacia el sitio de MP.
 * Vuelve sola a /pagos/resultado cuando termina (back_urls).
 */
export async function irAlCheckout(pagoId: number): Promise<void> {
	const checkout = await pagosApi.checkout(pagoId);
	window.location.assign(checkout.urlCheckout);
}

export function usePasarela(): ProveedorPasarela | null {
	const [proveedor, setProveedor] = useState<ProveedorPasarela | null>(null);

	useEffect(() => {
		let vigente = true;
		obtenerPasarela()
			.then((p) => vigente && setProveedor(p))
			.catch(() => undefined);
		return () => {
			vigente = false;
		};
	}, []);

	return proveedor;
}
