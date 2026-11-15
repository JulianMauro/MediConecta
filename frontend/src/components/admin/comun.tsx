import { useCallback, useEffect, useState, type ReactNode } from 'react';
import { ApiError } from '../../api/client';
import '../../styles/admin-extra.css';

/**
 * Piezas chicas que comparten las pantallas nuevas del panel (operación de flota, comercial,
 * pagos, auditoría...). Las secciones viejas tienen su propio markup; esto evita repetirlo
 * en cada pantalla nueva sin tocarlas.
 */

export function mensajeDe(err: unknown, porDefecto = 'algo salió mal'): string {
	return err instanceof ApiError ? err.message : porDefecto;
}

/** Carga un recurso al montar (y cuando cambian las dependencias) y deja recargarlo a mano. */
export function useCarga<T>(cargar: () => Promise<T>, dependencias: unknown[] = []) {
	const [datos, setDatos] = useState<T | null>(null);
	const [cargando, setCargando] = useState(true);
	const [error, setError] = useState<string | null>(null);

	// eslint-disable-next-line react-hooks/exhaustive-deps
	const memo = useCallback(cargar, dependencias);

	const recargar = useCallback(() => {
		setCargando(true);
		return memo()
			.then((d) => {
				setDatos(d);
				setError(null);
			})
			.catch((e) => setError(mensajeDe(e, 'no se pudo cargar')))
			.finally(() => setCargando(false));
	}, [memo]);

	useEffect(() => {
		recargar();
	}, [recargar]);

	return { datos, cargando, error, recargar, setDatos };
}

interface PestanasProps<T extends string> {
	actual: T;
	opciones: { id: T; etiqueta: string; contador?: number }[];
	onCambio: (id: T) => void;
}

export function Pestanas<T extends string>({ actual, opciones, onCambio }: PestanasProps<T>) {
	return (
		<div className="pestanas-admin" role="tablist">
			{opciones.map((o) => (
				<button
					key={o.id}
					role="tab"
					aria-selected={actual === o.id}
					className={actual === o.id ? 'boton-chico activo' : 'boton-chico'}
					onClick={() => onCambio(o.id)}
				>
					{o.etiqueta}
					{o.contador !== undefined && o.contador > 0 ? ` (${o.contador})` : ''}
				</button>
			))}
		</div>
	);
}

export interface Columna<F> {
	titulo: string;
	celda: (fila: F) => ReactNode;
	/** Para la exportación CSV: el valor plano de la celda. Sin esto la columna no se exporta. */
	csv?: (fila: F) => string | number | null | undefined;
}

interface TablaProps<F> {
	titulo: string;
	columnas: Columna<F>[];
	filas: F[];
	clave: (fila: F) => string | number;
	vacio?: string;
}

export function Tabla<F>({ titulo, columnas, filas, clave, vacio = 'No hay nada para mostrar.' }: TablaProps<F>) {
	return (
		<div className="tabla-scroll">
			<table className="tabla tabla-apilable">
				<caption>{titulo}</caption>
				<thead>
					<tr>
						{columnas.map((c) => (
							<th key={c.titulo} scope="col">
								{c.titulo}
							</th>
						))}
					</tr>
				</thead>
				<tbody>
					{filas.map((f) => (
						<tr key={clave(f)}>
							{columnas.map((c) => (
								<td key={c.titulo} data-label={c.titulo}>
									{c.celda(f)}
								</td>
							))}
						</tr>
					))}
					{filas.length === 0 && (
						<tr>
							<td colSpan={columnas.length} className="ayuda">
								{vacio}
							</td>
						</tr>
					)}
				</tbody>
			</table>
		</div>
	);
}

/** Baja las filas visibles como CSV (con BOM para que Excel respete los acentos). */
export function exportarCsv<F>(nombre: string, columnas: Columna<F>[], filas: F[]) {
	const exportables = columnas.filter((c) => c.csv);
	const escapar = (v: unknown) => {
		const t = v === null || v === undefined ? '' : String(v);
		return /[",\n;]/.test(t) ? `"${t.replace(/"/g, '""')}"` : t;
	};
	const lineas = [
		exportables.map((c) => escapar(c.titulo)).join(';'),
		...filas.map((f) => exportables.map((c) => escapar(c.csv!(f))).join(';')),
	];
	const blob = new Blob(['﻿' + lineas.join('\r\n')], { type: 'text/csv;charset=utf-8' });
	const url = URL.createObjectURL(blob);
	const a = document.createElement('a');
	a.href = url;
	a.download = nombre;
	a.click();
	URL.revokeObjectURL(url);
}

export function fechaHora(iso: string | null | undefined): string {
	if (!iso) return '—';
	return new Date(iso).toLocaleString('es-AR', { dateStyle: 'short', timeStyle: 'short' });
}

export function pesos(valor: number | string | null | undefined): string {
	if (valor === null || valor === undefined) return '—';
	return `$ ${Number(valor).toLocaleString('es-AR', { minimumFractionDigits: 0, maximumFractionDigits: 2 })}`;
}

export function Estado({ cargando, error }: { cargando: boolean; error: string | null }) {
	if (cargando) return <p className="ayuda">Cargando…</p>;
	if (error) return <p className="error">{error}</p>;
	return null;
}
