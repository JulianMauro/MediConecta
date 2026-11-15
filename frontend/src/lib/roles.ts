import type { Rol } from '../types/dto';

/**
 * Lo que cada rol incluye ademas de si mismo. Es la misma jerarquia que Rol.incluye en el
 * backend: SUPERADMIN incluye a todo el personal; ADMIN, a OPERADOR, FINANZAS y AUDITOR; y
 * OPERADOR y FINANZAS, a AUDITOR (todo el personal puede mirar). Comparar con === dejaria
 * al superadmin afuera del panel.
 */
const INCLUYE: Record<Rol, Rol[]> = {
	SUPERADMIN: ['ADMIN', 'OPERADOR', 'FINANZAS', 'AUDITOR'],
	ADMIN: ['OPERADOR', 'FINANZAS', 'AUDITOR'],
	OPERADOR: ['AUDITOR'],
	FINANZAS: ['AUDITOR'],
	AUDITOR: [],
	CLIENTE: [],
};

export function tieneRol(actual: Rol, requerido: Rol): boolean {
	return actual === requerido || INCLUYE[actual].includes(requerido);
}

/** Cualquier rol que entra al panel de administración. */
export function esPersonal(rol: Rol): boolean {
	return rol !== 'CLIENTE';
}

const NOMBRES: Record<Rol, string> = {
	SUPERADMIN: 'Superadmin',
	ADMIN: 'Admin',
	OPERADOR: 'Operador de flota',
	FINANZAS: 'Finanzas',
	AUDITOR: 'Auditor (solo lectura)',
	CLIENTE: 'Cliente',
};

export function nombreRol(rol: Rol): string {
	return NOMBRES[rol];
}
