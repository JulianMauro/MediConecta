import type { Rol } from '../types/dto';

/**
 * Si el rol `actual` alcanza para lo que pide `requerido`. SUPERADMIN incluye a ADMIN.
 * Es la misma jerarquia que Rol.incluye en el backend: comparar con === dejaria al
 * superadmin afuera del panel de admin.
 */
export function tieneRol(actual: Rol, requerido: Rol): boolean {
	return actual === requerido || (actual === 'SUPERADMIN' && requerido === 'ADMIN');
}

const NOMBRES: Record<Rol, string> = {
	SUPERADMIN: 'Superadmin',
	ADMIN: 'Admin',
	CLIENTE: 'Cliente',
};

export function nombreRol(rol: Rol): string {
	return NOMBRES[rol];
}
