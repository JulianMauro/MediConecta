import type { MembresiaResponse } from '../../types/dto';

interface Props {
	membresias: MembresiaResponse[];
	/** Si no se pasa, la tabla es solo informativa (no muestra la fila de acciones). */
	onContratar?: (membresiaId: number) => void;
	contratando?: number | null;
	deshabilitado?: boolean;
	/**
	 * Plan que ya tiene un pago pendiente. Su boton pasa a ser "Pagar" (el backend
	 * devuelve ese mismo pago) y el de los demas planes se deshabilita: no se puede
	 * contratar otro hasta pagar o cancelar ese.
	 */
	pendienteId?: number | null;
}

/** Cada fila es un atributo comparable entre planes, no un plan. */
const ATRIBUTOS: { etiqueta: string; valor: (m: MembresiaResponse) => string }[] = [
	{ etiqueta: 'Precio', valor: (m) => `$${m.precio}` },
	{ etiqueta: 'Duración', valor: (m) => `${m.duracionDias} día${m.duracionDias === 1 ? '' : 's'}` },
	{ etiqueta: 'Minutos por viaje', valor: (m) => `${m.tiempoPermitidoMinutos} min` },
	{ etiqueta: 'Viajes por día', valor: (m) => `${m.viajesPorDia}` },
	{
		etiqueta: 'Espera entre viajes',
		valor: (m) => (m.tiempoEsperaMinutos > 0 ? `${m.tiempoEsperaMinutos} min` : 'Sin espera'),
	},
	{ etiqueta: 'Minuto extra', valor: (m) => `$${m.tarifaMinutoExtra}` },
	{ etiqueta: 'Incluye', valor: (m) => m.descripcion ?? '—' },
];

/**
 * Comparativa de planes en tabla, no en grilla de tarjetas: alinea el mismo atributo
 * en la misma fila para todos los planes, que es lo que la persona necesita comparar.
 * Estructura tomada de la pagina de planes de Citi Bike.
 */
export function ComparativaPlanes({ membresias, onContratar, contratando, deshabilitado, pendienteId }: Props) {
	/*
	 * Mientras se genera un pago se deshabilitan TODOS los botones, no solo el del
	 * plan tocado: antes se podia tocar otro plan en el medio y salian dos pagos.
	 */
	const botonContratar = (m: MembresiaResponse) =>
		onContratar && (
			<button
				type="button"
				onClick={() => onContratar(m.id)}
				disabled={
					deshabilitado || contratando != null || (pendienteId != null && pendienteId !== m.id)
				}
				aria-busy={contratando === m.id}
			>
				{contratando === m.id
					? 'Generando pago…'
					: pendienteId === m.id
						? `Pagar ${m.nombre}`
						: `Contratar ${m.nombre}`}
			</button>
		);

	if (membresias.length === 0) {
		return <p className="ayuda">Todavía no hay planes disponibles para contratar — hablalo con un admin.</p>;
	}

	/*
	 * La tabla va dentro de una .tarjeta y no suelta sobre la pagina: el fondo del
	 * body es un patron de mucho contraste y el texto encima queda ilegible. Es la
	 * misma regla que ya siguen .encabezado-pagina y SuscripcionSection.
	 */
	return (
		<section className="tarjeta">
			{/*
			 * En el celular la tabla no entra: tres planes en columnas piden ~520px y
			 * obligaban a scrollear de costado para ver el boton de contratar. Ahi se
			 * muestra esta lista, un plan debajo del otro con sus mismos atributos y su
			 * boton al pie, al alcance del pulgar. Solo una de las dos versiones esta
			 * visible a la vez (display: none), asi que el lector de pantalla tampoco
			 * las lee duplicadas.
			 */}
			<ul className="planes-movil">
				{membresias.map((m) => (
					<li key={m.id} className="plan-movil">
						<div className="plan-movil-cabecera">
							<h3>
								{m.nombre} {m.promocional && <span className="pill pill-en_reparacion">Promo</span>}
							</h3>
							<span className="plan-movil-precio">${m.precio}</span>
						</div>
						<dl className="plan-movil-atributos">
							{ATRIBUTOS.filter((attr) => attr.etiqueta !== 'Precio').map((attr) => (
								<div key={attr.etiqueta}>
									<dt>{attr.etiqueta}</dt>
									<dd>{attr.valor(m)}</dd>
								</div>
							))}
						</dl>
						{botonContratar(m)}
					</li>
				))}
			</ul>
			<div className="tabla-scroll planes-tabla">
				<table className="tabla tabla-planes">
					<caption>
						Comparación de los {membresias.length} planes disponibles. Cada fila es una característica; cada columna, un plan.
					</caption>
					<thead>
						<tr>
							<th scope="col">
								<span className="solo-lectores">Característica</span>
							</th>
							{membresias.map((m) => (
								<th key={m.id} scope="col" className="plan-columna">
									{m.nombre}
									{m.promocional && <span className="pill pill-en_reparacion">Promo</span>}
									<span className="plan-precio-th">${m.precio}</span>
								</th>
							))}
						</tr>
					</thead>
					<tbody>
						{ATRIBUTOS.map((attr) => (
							<tr key={attr.etiqueta}>
								<th scope="row">{attr.etiqueta}</th>
								{membresias.map((m) => (
									<td key={m.id}>{attr.valor(m)}</td>
								))}
							</tr>
						))}
					</tbody>
					{onContratar && (
						<tfoot>
							<tr>
								<th scope="row">
									<span className="solo-lectores">Contratar</span>
								</th>
								{membresias.map((m) => (
									<td key={m.id}>{botonContratar(m)}</td>
								))}
							</tr>
						</tfoot>
					)}
				</table>
			</div>
		</section>
	);
}
