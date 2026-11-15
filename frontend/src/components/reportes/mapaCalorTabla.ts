import { DIAS, HORAS } from './diasHoras';

/** Las mismas celdas como filas de tabla (día + 24 horas) para "Ver como tabla". */
export function mapaCalorATabla(celdas: number[][]): { columnas: string[]; filas: (string | number)[][] } {
	return {
		columnas: ['Día', ...HORAS.map((h) => String(h).padStart(2, '0'))],
		filas: DIAS.map((dia, d) => [dia, ...HORAS.map((h) => celdas[d]?.[h] ?? 0)]),
	};
}
