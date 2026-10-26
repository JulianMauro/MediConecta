import { plural } from '../../lib/plural';
import type { ModuloMigracion } from '../../types/dto';

const NOMBRES: Record<ModuloMigracion, [singular: string, plural: string]> = {
	PLANES: ['plan', 'planes'],
	ESTACIONES: ['estación', 'estaciones'],
	BICICLETAS: ['bicicleta', 'bicicletas'],
	USUARIOS: ['usuario', 'usuarios'],
};

/** "1 plan", "3 bicicletas". */
export function cantidadModulo(modulo: ModuloMigracion, cantidad: number): string {
	const [singular, varios] = NOMBRES[modulo];
	return plural(cantidad, singular, varios);
}

/** La ruta del backend tal cual ("usuarios[3].email"); la vacia es un problema del archivo entero. */
export function rutaLegible(ruta: string): string {
	return ruta === '' ? 'Archivo' : ruta;
}
