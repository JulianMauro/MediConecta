const moneda = new Intl.NumberFormat('es-AR', { style: 'currency', currency: 'ARS', maximumFractionDigits: 0 });
const entero = new Intl.NumberFormat('es-AR');
const porcentaje = new Intl.NumberFormat('es-AR', { style: 'percent', maximumFractionDigits: 0 });

export const formatearMoneda = (n: number) => moneda.format(n);
export const formatearEntero = (n: number) => entero.format(n);
export const formatearPorcentaje = (fraccion: number) => porcentaje.format(fraccion);

/** "35 min", "2 h 10 min", "3 días": la antigüedad de algo que está esperando. */
export function formatearEspera(minutos: number | null): string {
	if (minutos === null) return '—';
	if (minutos < 60) return `${minutos} min`;
	const horas = Math.floor(minutos / 60);
	if (horas < 48) return `${horas} h ${minutos % 60} min`;
	return `${Math.floor(horas / 24)} días`;
}

export type Formato = 'entero' | 'decimal' | 'moneda' | 'minutos' | 'porcentaje' | 'dias';

const decimal = new Intl.NumberFormat('es-AR', { maximumFractionDigits: 1 });

/** Un valor de un reporte según su tipo. null es "sin datos", nunca "0". */
export function formatearValor(formato: Formato, valor: number | null): string {
	if (valor === null) return '—';
	switch (formato) {
		case 'moneda':
			return formatearMoneda(valor);
		case 'minutos':
			return `${decimal.format(valor)} min`;
		case 'porcentaje':
			return `${decimal.format(valor)} %`;
		case 'dias':
			return `${formatearEntero(valor)} d`;
		case 'decimal':
			return decimal.format(valor);
		default:
			return formatearEntero(valor);
	}
}
