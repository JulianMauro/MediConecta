import { useState } from 'react';
import { reportesApi, type Area } from '../../api/reportes';

interface Props {
	area: Area;
	/** Tabla del backend: "indicadores", "series.<clave>" o "rankings.<clave>". */
	tabla: string;
	/** Los filtros tal como se mandan al backend. */
	query: string;
	etiqueta?: string;
}

/**
 * Baja el CSV de una tabla. Lo genera el backend para que exporte todas las filas del rango y
 * con el mismo cálculo que la pantalla; la exportación queda registrada en el servidor.
 */
export function BotonExportar({ area, tabla, query, etiqueta = 'Exportar CSV' }: Props) {
	const [bajando, setBajando] = useState(false);
	const [error, setError] = useState<string | null>(null);

	async function exportar() {
		setBajando(true);
		setError(null);
		try {
			const { blob, nombre } = await reportesApi.csv(area, tabla, query);
			const url = URL.createObjectURL(blob);
			const a = document.createElement('a');
			a.href = url;
			a.download = nombre;
			document.body.appendChild(a);
			a.click();
			a.remove();
			URL.revokeObjectURL(url);
		} catch (e) {
			setError(e instanceof Error ? e.message : 'No se pudo exportar.');
		} finally {
			setBajando(false);
		}
	}

	return (
		<>
			<button type="button" className="boton-secundario boton-chico" onClick={() => void exportar()} disabled={bajando}>
				{bajando ? 'Exportando…' : etiqueta}
			</button>
			{error && (
				<span className="error" role="alert">
					{error}
				</span>
			)}
		</>
	);
}
