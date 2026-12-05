import type { AuthResponse } from '../types/dto';

const BASE_URL = import.meta.env.VITE_API_URL ?? 'http://localhost:8080';

const ACCESS_TOKEN_KEY = 'peoplebikes.accessToken';
const REFRESH_TOKEN_KEY = 'peoplebikes.refreshToken';

export function getAccessToken(): string | null {
	return localStorage.getItem(ACCESS_TOKEN_KEY);
}

export function getRefreshToken(): string | null {
	return localStorage.getItem(REFRESH_TOKEN_KEY);
}

export function guardarTokens(auth: AuthResponse): void {
	localStorage.setItem(ACCESS_TOKEN_KEY, auth.accessToken);
	localStorage.setItem(REFRESH_TOKEN_KEY, auth.refreshToken);
}

export function limpiarTokens(): void {
	localStorage.removeItem(ACCESS_TOKEN_KEY);
	localStorage.removeItem(REFRESH_TOKEN_KEY);
}

export class ApiError extends Error {
	status: number;
	/** El body de la respuesta de error, para los endpoints que mandan mas que un mensaje (ej. el reporte de una migracion con 422). */
	datos?: unknown;

	constructor(status: number, mensaje: string, datos?: unknown) {
		super(mensaje);
		this.status = status;
		this.datos = datos;
	}
}

/** Evita disparar varios refresh en paralelo cuando varios requests pegan 401 al mismo tiempo. */
let refrescoEnCurso: Promise<boolean> | null = null;

async function intentarRefresh(): Promise<boolean> {
	const refreshToken = getRefreshToken();
	if (!refreshToken) {
		return false;
	}

	if (!refrescoEnCurso) {
		refrescoEnCurso = fetch(`${BASE_URL}/api/auth/refresh`, {
			method: 'POST',
			headers: { 'Content-Type': 'application/json' },
			body: JSON.stringify({ refreshToken }),
		})
			.then(async (res) => {
				if (!res.ok) return false;
				const auth = (await res.json()) as AuthResponse;
				guardarTokens(auth);
				return true;
			})
			.catch(() => false)
			.finally(() => {
				refrescoEnCurso = null;
			});
	}

	return refrescoEnCurso;
}

interface Opciones {
	body?: unknown;
	headers?: Record<string, string>;
	autenticado?: boolean;
}

/**
 * Wrapper unico de fetch: agrega el JSON, el Authorization header, y reintenta una vez si el access token vencio.
 * Un body FormData (subida de archivos) va tal cual y sin Content-Type: el navegador arma el
 * multipart con su boundary, y si se lo pisara el backend no podria leer las partes.
 */
async function request<T>(method: string, path: string, opciones: Opciones = {}, reintentar = true): Promise<T> {
	const { body, autenticado = true } = opciones;
	const esFormulario = body instanceof FormData;

	const headers: Record<string, string> = esFormulario ? {} : { 'Content-Type': 'application/json' };
	Object.assign(headers, opciones.headers);
	if (autenticado) {
		const token = getAccessToken();
		if (token) headers.Authorization = `Bearer ${token}`;
	}

	const res = await fetch(`${BASE_URL}${path}`, {
		method,
		headers,
		body: esFormulario ? body : body !== undefined ? JSON.stringify(body) : undefined,
	});

	if (res.status === 401 && autenticado && reintentar) {
		const refrescado = await intentarRefresh();
		if (refrescado) {
			return request<T>(method, path, opciones, false);
		}
		limpiarTokens();
		throw new ApiError(401, 'sesion vencida, iniciá sesión de nuevo');
	}

	if (res.status === 204) {
		return undefined as T;
	}

	const texto = await res.text();
	const data = texto ? JSON.parse(texto) : undefined;

	if (!res.ok) {
		const mensaje = (data && (data.detail ?? data.message ?? data.error)) || `error ${res.status}`;
		throw new ApiError(res.status, mensaje, data);
	}

	return data as T;
}

export const api = {
	get: <T>(path: string, opciones?: Opciones) => request<T>('GET', path, opciones),
	post: <T>(path: string, body?: unknown, opciones?: Opciones) => request<T>('POST', path, { ...opciones, body }),
	put: <T>(path: string, body?: unknown, opciones?: Opciones) => request<T>('PUT', path, { ...opciones, body }),
	patch: <T>(path: string, body?: unknown, opciones?: Opciones) => request<T>('PATCH', path, { ...opciones, body }),
	del: <T>(path: string, opciones?: Opciones) => request<T>('DELETE', path, opciones),
};

/**
 * Baja un archivo (CSV) con el token de sesion. No pasa por request() porque la respuesta no es
 * JSON; si el token vencio hace el mismo refresh y reintenta una vez.
 */
export async function descargarArchivo(path: string, reintentar = true): Promise<{ blob: Blob; nombre: string }> {
	const token = getAccessToken();
	const res = await fetch(`${BASE_URL}${path}`, { headers: token ? { Authorization: `Bearer ${token}` } : {} });

	if (res.status === 401 && reintentar && (await intentarRefresh())) {
		return descargarArchivo(path, false);
	}
	if (!res.ok) {
		let mensaje = `error ${res.status}`;
		try {
			const data = await res.json();
			mensaje = data.detail ?? data.message ?? data.error ?? mensaje;
		} catch {
			// el cuerpo no era JSON: queda el mensaje por defecto
		}
		throw new ApiError(res.status, mensaje);
	}
	const disposicion = res.headers.get('Content-Disposition') ?? '';
	const nombre = /filename\*?=(?:UTF-8'')?"?([^";]+)"?/i.exec(disposicion)?.[1] ?? 'reporte.csv';
	return { blob: await res.blob(), nombre: decodeURIComponent(nombre) };
}
