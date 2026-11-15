/** Fechas locales como texto AAAA-MM-DD, que es lo que reciben los reportes (el backend las convierte a su zona). */

export function aTexto(fecha: Date): string {
	const mes = String(fecha.getMonth() + 1).padStart(2, '0');
	const dia = String(fecha.getDate()).padStart(2, '0');
	return `${fecha.getFullYear()}-${mes}-${dia}`;
}

export function sumarDias(fecha: Date, dias: number): Date {
	const copia = new Date(fecha);
	copia.setDate(copia.getDate() + dias);
	return copia;
}

export type PresetRango = 'hoy' | '7d' | '30d' | 'mes' | 'mes-anterior';

export const PRESETS: { id: PresetRango; etiqueta: string }[] = [
	{ id: 'hoy', etiqueta: 'Hoy' },
	{ id: '7d', etiqueta: '7 días' },
	{ id: '30d', etiqueta: '30 días' },
	{ id: 'mes', etiqueta: 'Este mes' },
	{ id: 'mes-anterior', etiqueta: 'Mes anterior' },
];

export function rangoDePreset(preset: PresetRango, hoy = new Date()): { desde: string; hasta: string } {
	switch (preset) {
		case 'hoy':
			return { desde: aTexto(hoy), hasta: aTexto(hoy) };
		case '7d':
			return { desde: aTexto(sumarDias(hoy, -6)), hasta: aTexto(hoy) };
		case '30d':
			return { desde: aTexto(sumarDias(hoy, -29)), hasta: aTexto(hoy) };
		case 'mes':
			return { desde: aTexto(new Date(hoy.getFullYear(), hoy.getMonth(), 1)), hasta: aTexto(hoy) };
		case 'mes-anterior':
			return {
				desde: aTexto(new Date(hoy.getFullYear(), hoy.getMonth() - 1, 1)),
				hasta: aTexto(new Date(hoy.getFullYear(), hoy.getMonth(), 0)),
			};
	}
}

/** Etiqueta corta de un balde del backend ("2026-11-03T14:00", "2026-11-03", "2026-11") para el eje X. */
export function etiquetaPeriodo(periodo: string, agrupar: string): string {
	if (agrupar === 'HORA') return `${periodo.slice(8, 10)}/${periodo.slice(5, 7)} ${periodo.slice(11, 16)}`;
	if (agrupar === 'MES') return `${periodo.slice(5, 7)}/${periodo.slice(0, 4)}`;
	const dia = `${periodo.slice(8, 10)}/${periodo.slice(5, 7)}`;
	return agrupar === 'SEMANA' ? `sem. ${dia}` : dia;
}
