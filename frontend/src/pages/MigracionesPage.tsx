import { useEffect, useState, type ChangeEvent } from 'react';
import { migracionesApi } from '../api/migraciones';
import { ApiError } from '../api/client';
import { Field } from '../components/ui/Field';
import { Modal } from '../components/ui/Modal';
import { HistorialMigraciones } from '../components/migracion/HistorialMigraciones';
import { ReporteRevision, TablaProblemas } from '../components/migracion/ReporteRevision';
import { cantidadModulo } from '../components/migracion/textos';
import type { MigracionResponse, ReporteMigracion, ResultadoMigracion } from '../types/dto';

/** Mismo tope que spring.servlet.multipart.max-file-size: avisar antes de subir 50 MB para nada. */
const MAX_BYTES = 10 * 1024 * 1024;

function tamanio(bytes: number): string {
	return bytes < 1024 * 1024 ? `${Math.ceil(bytes / 1024)} KB` : `${(bytes / 1024 / 1024).toFixed(1)} MB`;
}

function esReporte(datos: unknown): datos is ReporteMigracion {
	return typeof datos === 'object' && datos !== null && 'valido' in datos && 'errores' in datos;
}

/**
 * Migration Manager: una empresa que ya opera bicis migra su flota, sus planes y sus
 * usuarios subiendo un archivo. Solo SUPERADMIN (la ruta y el backend lo exigen).
 *
 * Tres pasos: subir (y se revisa solo, sin escribir nada), ejecutar si la revision no
 * encontro problemas, y el historial de lo ejecutado.
 */
export function MigracionesPage() {
	const [archivo, setArchivo] = useState<File | null>(null);
	/** Cambia para vaciar el input de archivo despues de migrar (un input file no se controla con value). */
	const [claveInput, setClaveInput] = useState(0);
	const [reporte, setReporte] = useState<ReporteMigracion | null>(null);
	const [revisando, setRevisando] = useState(false);
	const [confirmando, setConfirmando] = useState(false);
	const [ejecutando, setEjecutando] = useState(false);
	const [resultado, setResultado] = useState<ResultadoMigracion | null>(null);
	const [error, setError] = useState<string | null>(null);
	const [historial, setHistorial] = useState<MigracionResponse[]>([]);
	const [cargandoHistorial, setCargandoHistorial] = useState(true);

	function recargarHistorial() {
		migracionesApi
			.historial()
			.then(setHistorial)
			.catch(() => {})
			.finally(() => setCargandoHistorial(false));
	}

	useEffect(recargarHistorial, []);

	async function revisar(seleccionado: File) {
		setError(null);
		setReporte(null);
		setRevisando(true);
		try {
			setReporte(await migracionesApi.validar(seleccionado));
		} catch (err) {
			setError(err instanceof ApiError ? err.message : 'no se pudo revisar el archivo');
		} finally {
			setRevisando(false);
		}
	}

	function elegirArchivo(e: ChangeEvent<HTMLInputElement>) {
		const seleccionado = e.target.files?.[0] ?? null;
		setArchivo(seleccionado);
		setResultado(null);
		setReporte(null);
		setError(null);
		if (!seleccionado) return;
		if (seleccionado.size > MAX_BYTES) {
			setError(`El archivo pesa ${tamanio(seleccionado.size)} y el máximo es 10 MB: dividilo en varios.`);
			return;
		}
		// Revisar no escribe nada: se hace solo, sin pedir un click de mas.
		revisar(seleccionado);
	}

	async function ejecutar() {
		if (!archivo) return;
		setEjecutando(true);
		setError(null);
		try {
			const res = await migracionesApi.ejecutar(archivo);
			setResultado(res);
			setReporte(null);
			setArchivo(null);
			setClaveInput((n) => n + 1);
		} catch (err) {
			if (err instanceof ApiError && err.status === 422 && esReporte(err.datos)) {
				// La base cambio desde la revision (ej. alguien registro un email del archivo).
				setReporte(err.datos);
				setError('Desde la revisión cambiaron datos en el sistema y el archivo ya no es válido. No se escribió nada.');
			} else {
				setError(err instanceof ApiError ? err.message : 'no se pudo ejecutar la migración');
			}
		} finally {
			setEjecutando(false);
			setConfirmando(false);
			// Un intento fallido tambien queda registrado.
			recargarHistorial();
		}
	}

	async function descargarPlantilla() {
		setError(null);
		try {
			const plantilla = await migracionesApi.plantilla();
			const blob = new Blob([JSON.stringify(plantilla, null, 2)], { type: 'application/json' });
			const url = URL.createObjectURL(blob);
			const enlace = document.createElement('a');
			enlace.href = url;
			enlace.download = 'plantilla-migracion-v1.json';
			enlace.click();
			URL.revokeObjectURL(url);
		} catch (err) {
			setError(err instanceof ApiError ? err.message : 'no se pudo descargar la plantilla');
		}
	}

	return (
		<div className="contenido">
			<header className="encabezado-pagina">
				<h1>Migrar una empresa</h1>
				<p className="bajada">
					Pasá a PeopleBikes la operación de una empresa que ya tiene bicis en la calle: sus estaciones con las bicis
					ancladas, sus planes y sus usuarios, desde un solo archivo.
				</p>
			</header>

			<section className="tarjeta" aria-labelledby="titulo-archivo">
				<div className="tarjeta-encabezado">
					<div>
						<h2 id="titulo-archivo">Archivo</h2>
						<p className="ayuda">
							Un JSON con cualquiera de estas secciones: <code>planes</code>, <code>estaciones</code>,{' '}
							<code>bicicletas</code> y <code>usuarios</code>. Las que no vengan no se tocan. Las claves de los
							usuarios van hasheadas, nunca en texto plano.
						</p>
					</div>
					<button className="boton-secundario" onClick={descargarPlantilla}>
						Descargar plantilla
					</button>
				</div>

				<Field label="Archivo de migración" htmlFor="archivo-migracion" helpText="JSON de hasta 10 MB y 5000 filas en total. Se revisa al elegirlo, sin escribir nada.">
					<input
						key={claveInput}
						id="archivo-migracion"
						type="file"
						accept=".json,application/json"
						onChange={elegirArchivo}
						disabled={revisando || ejecutando}
					/>
				</Field>
				{archivo && (
					<p className="ayuda">
						{archivo.name} · {tamanio(archivo.size)}
					</p>
				)}
				{error && <p className="aviso aviso-alerta">{error}</p>}
			</section>

			<div aria-live="polite">
				{revisando && (
					<section className="tarjeta">
						<p className="ayuda">Revisando {archivo?.name}...</p>
					</section>
				)}

				{reporte && (
					<section className="tarjeta" aria-labelledby="titulo-revision">
						<div className="tarjeta-encabezado">
							<h2 id="titulo-revision">Revisión</h2>
							<div className="acciones-migracion">
								{archivo && (
									<button className="boton-secundario" onClick={() => revisar(archivo)} disabled={revisando}>
										Revisar de nuevo
									</button>
								)}
								<button
									onClick={() => setConfirmando(true)}
									disabled={!reporte.valido || !archivo || ejecutando}
								>
									Ejecutar migración
								</button>
							</div>
						</div>
						<ReporteRevision reporte={reporte} />
					</section>
				)}

				{resultado && <ResultadoEjecucion resultado={resultado} />}
			</div>

			<HistorialMigraciones migraciones={historial} cargando={cargandoHistorial} />

			{confirmando && reporte && (
				<Modal
					title="¿Ejecutar la migración?"
					description="Se crea todo en una sola operación: si algo falla, no queda nada a medias. Un archivo ya migrado no se puede volver a ejecutar."
					onClose={() => !ejecutando && setConfirmando(false)}
					footer={
						<>
							<button className="boton-secundario" onClick={() => setConfirmando(false)} disabled={ejecutando}>
								Cancelar
							</button>
							<button onClick={ejecutar} disabled={ejecutando}>
								{ejecutando ? 'Migrando...' : 'Ejecutar'}
							</button>
						</>
					}
				>
					<p>Se van a crear:</p>
					<ul className="lista-simple">
						{reporte.modulos
							.filter((m) => m.filas > 0)
							.map((m) => (
								<li key={m.modulo}>{cantidadModulo(m.modulo, m.filas)}</li>
							))}
					</ul>
					{reporte.advertencias.length > 0 && (
						<p className="ayuda">
							Hay advertencias en la revisión: leelas antes de seguir.
						</p>
					)}
				</Modal>
			)}
		</div>
	);
}

function ResultadoEjecucion({ resultado }: { resultado: ResultadoMigracion }) {
	const { migracion, advertencias } = resultado;
	const creados: [string, number][] = [
		['Planes creados', migracion.planesCreados],
		['Estaciones creadas', migracion.estacionesCreadas],
		['Bicicletas creadas', migracion.bicicletasCreadas],
		['Usuarios creados', migracion.usuariosCreados],
	];

	return (
		<section className="tarjeta" aria-labelledby="titulo-resultado">
			<h2 id="titulo-resultado">Migración completa</h2>
			<p className="aviso aviso-ok">
				{migracion.empresa ? `${migracion.empresa} ya opera en PeopleBikes.` : 'La migración terminó bien.'} Las bicis
				quedaron ancladas y disponibles, y los usuarios entran con su clave de siempre.
			</p>
			{creados
				.filter(([, n]) => n > 0)
				.map(([nombre, n]) => (
					<dl className="detalle" key={nombre}>
						<dt>{nombre}</dt>
						<dd>{n}</dd>
					</dl>
				))}
			{advertencias.length > 0 && (
				<TablaProblemas
					titulo="Para revisar"
					descripcion="La migración se hizo, pero esto quedó pendiente."
					problemas={advertencias}
				/>
			)}
		</section>
	);
}
