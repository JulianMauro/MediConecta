import { api } from './client';
import type { UsuarioRequest, UsuarioResponse } from '../types/dto';

/** Endpoints solo para ADMIN: el backend devuelve 403 a cualquier otro rol. */
export const usuariosApi = {
	listar: () => api.get<UsuarioResponse[]>('/api/usuarios'),
	crear: (req: UsuarioRequest) => api.post<UsuarioResponse>('/api/usuarios', req),
};
