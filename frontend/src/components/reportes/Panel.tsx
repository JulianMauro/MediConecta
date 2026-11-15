import { useId, useState, type ReactNode } from 'react';
import type { Area } from '../../api/reportes';
import { BotonExportar } from './BotonExportar';
import { VistaTabla } from './VistaTabla';

interface Props {
	titulo: string;
	ayuda?: string;
	area: Area;
	query: string;
	/** Tabla de CSV; sin ella no hay botón de exportar. */
	csv?: string;
	/** Hay algo para mostrar. Si no, el panel dice qué va a aparecer en vez de dibujar un gráfico vacío. */
	hayDatos: boolean;
	/** Alternativa en tabla de lo que se dibuja; sin ella no hay "Ver como tabla". */
	tabla?: { columnas: string[]; filas: (string | number)[][] };
	/** Si el panel ya es una tabla no necesita el botón de ver como tabla. */
	children: ReactNode;
}

/** Marco de un gráfico o tabla: título, ayuda, exportar y ver como tabla, y el estado vacío. */
export function Panel({ titulo, ayuda, area, query, csv, hayDatos, tabla, children }: Props) {
	const [verTabla, setVerTabla] = useState(false);
	const id = useId();

	return (
		<section className="panel-reporte" aria-labelledby={id}>
			<header className="panel-reporte-encabezado">
				<div>
					<h3 id={id}>{titulo}</h3>
					{ayuda && <p className="texto-suave">{ayuda}</p>}
				</div>
				<div className="panel-reporte-acciones">
					{tabla && hayDatos && (
						<button
							type="button"
							className="boton-secundario boton-chico"
							aria-pressed={verTabla}
							onClick={() => setVerTabla((v) => !v)}
						>
							{verTabla ? 'Ver gráfico' : 'Ver como tabla'}
						</button>
					)}
					{csv && <BotonExportar area={area} tabla={csv} query={query} />}
				</div>
			</header>
			{!hayDatos ? (
				<p className="texto-suave panel-reporte-vacio">Todavía no hay datos en este rango.</p>
			) : verTabla && tabla ? (
				<VistaTabla columnas={tabla.columnas} filas={tabla.filas} />
			) : (
				children
			)}
		</section>
	);
}
