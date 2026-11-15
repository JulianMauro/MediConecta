import type { Area } from '../../api/reportes';
import type { Formato } from '../../lib/formato';

/**
 * Qué muestra cada pestaña de reportes: los indicadores de arriba y los paneles, en orden. Las
 * claves son las del backend (ver ReporteOperacionService, ReporteComercialService, etc.).
 * Las series apiladas comparten prefijo ("tickets" junta "tickets.PAGO", "tickets.ANCLAJE"...).
 */

export interface IndicadorCfg {
	clave: string;
	titulo: string;
	formato: Formato;
	/** Del estado de ahora, no del rango: no se compara con el período anterior. */
	puntual?: boolean;
	/** Menos es mejor (rechazos, esperas): para colorear la variación sin confundir. */
	detalle?: string;
}

export type PanelCfg =
	| {
			tipo: 'serie';
			titulo: string;
			ayuda?: string;
			serie: string;
			modo: 'linea' | 'area' | 'barras' | 'apilado';
			formato: Formato;
	  }
	| {
			tipo: 'ranking';
			titulo: string;
			ayuda?: string;
			ranking: string;
			modo: 'barras' | 'divergente' | 'torta' | 'tabla';
			formato: Formato;
			columna?: string;
	  }
	| { tipo: 'mapaCalor'; titulo: string; ayuda?: string };

export interface AreaCfg {
	area: Area;
	titulo: string;
	descripcion: string;
	indicadores: IndicadorCfg[];
	paneles: PanelCfg[];
}

/** Nombre legible de una serie apilada a partir del sufijo que manda el backend. */
export const NOMBRES_SERIE: Record<string, string> = {
	MEMBRESIA: 'Membresías',
	TIEMPO_EXTRA: 'Tiempo extra',
	ANCLAJE: 'Anclaje',
	BICICLETA: 'Bicicleta',
	PAGO: 'Pago',
	CUENTA: 'Cuenta',
	OTRO: 'Otro',
	ACTIVO: 'Activos',
	SALDADO: 'Saldados',
	ANULADO: 'Anulados',
	BLOQUEADAS: 'Bloqueos',
	DESBLOQUEADAS: 'Desbloqueos',
	valor: 'Valor',
};

export const AREAS_CFG: Record<Area, AreaCfg> = {
	operacion: {
		area: 'operacion',
		titulo: 'Operación',
		descripcion: '¿Cuánto y cómo se usan las bicis?',
		indicadores: [
			{ clave: 'viajes', titulo: 'Viajes', formato: 'entero', detalle: 'Incluye los que siguen en curso' },
			{ clave: 'duracionPromedioMin', titulo: 'Duración promedio', formato: 'minutos' },
			{ clave: 'duracionMedianaMin', titulo: 'Duración mediana', formato: 'minutos' },
			{ clave: 'duracionP90Min', titulo: 'Duración p90', formato: 'minutos', detalle: '9 de cada 10 viajes duran menos' },
			{ clave: 'pctExceso', titulo: 'Viajes con exceso', formato: 'porcentaje', detalle: 'De los viajes terminados' },
			{ clave: 'pctExcesoCondonado', titulo: 'Excesos condonados', formato: 'porcentaje', detalle: 'De los que se pasaron' },
		],
		paneles: [
			{ tipo: 'serie', titulo: 'Viajes por período', serie: 'viajesPorPeriodo', modo: 'linea', formato: 'entero' },
			{ tipo: 'mapaCalor', titulo: 'Cuándo se usan', ayuda: 'Viajes por día de la semana y hora de inicio.' },
			{ tipo: 'ranking', titulo: 'Duración de los viajes', ranking: 'histogramaDuracion', modo: 'barras', formato: 'entero' },
			{ tipo: 'serie', titulo: 'Viajes que se pasaron del tiempo', serie: 'viajesConExceso', modo: 'linea', formato: 'entero' },
			{ tipo: 'ranking', titulo: 'Estaciones de origen', ayuda: 'Las 10 con más salidas.', ranking: 'origenes', modo: 'barras', formato: 'entero' },
			{ tipo: 'ranking', titulo: 'Estaciones de destino', ayuda: 'Las 10 con más llegadas.', ranking: 'destinos', modo: 'barras', formato: 'entero' },
			{ tipo: 'ranking', titulo: 'Rutas más frecuentes', ranking: 'rutas', modo: 'tabla', formato: 'entero', columna: 'Viajes' },
			{
				tipo: 'ranking',
				titulo: 'Balance por estación',
				ayuda: 'Llegadas menos salidas. Negativo: la estación se vacía y necesita bicis.',
				ranking: 'balanceEstaciones',
				modo: 'divergente',
				formato: 'entero',
			},
			{ tipo: 'ranking', titulo: 'Viajes por plan', ranking: 'viajesPorPlan', modo: 'torta', formato: 'entero' },
			{
				tipo: 'serie',
				titulo: 'Usuarios en viaje',
				ayuda: 'Máximo de las fotos horarias de cada período. Donde no hay foto no se dibuja nada.',
				serie: 'usuariosEnViaje',
				modo: 'area',
				formato: 'entero',
			},
		],
	},
	comercial: {
		area: 'comercial',
		titulo: 'Comercial',
		descripcion: '¿Cuánto se cobra, de qué, y cómo evolucionan los planes?',
		indicadores: [
			{ clave: 'recaudacion', titulo: 'Recaudación', formato: 'moneda', detalle: 'Pagos aprobados en el rango' },
			{ clave: 'recaudacionMembresias', titulo: 'En membresías', formato: 'moneda' },
			{ clave: 'recaudacionTiempoExtra', titulo: 'En tiempo extra', formato: 'moneda' },
			{ clave: 'ticketPromedio', titulo: 'Ticket promedio', formato: 'moneda' },
			{ clave: 'tasaRechazoPct', titulo: 'Tasa de rechazo', formato: 'porcentaje', detalle: 'Rechazados / (pagados + rechazados)' },
			{ clave: 'altasSuscripciones', titulo: 'Suscripciones nuevas', formato: 'entero' },
			{ clave: 'cancelaciones', titulo: 'Canceladas', formato: 'entero', detalle: 'De las contratadas en el rango' },
			{ clave: 'renovacionPct', titulo: 'Renovación', formato: 'porcentaje', detalle: 'De las que vencieron, contrataron otra en 7 días' },
			{ clave: 'conversionPct', titulo: 'Conversión', formato: 'porcentaje', detalle: 'Registrados en el rango que ya pagaron un plan' },
			{ clave: 'suscripcionesVigentes', titulo: 'Suscripciones vigentes', formato: 'entero', puntual: true },
			{ clave: 'pagosPendientes', titulo: 'Pagos pendientes', formato: 'entero', puntual: true },
		],
		paneles: [
			{ tipo: 'serie', titulo: 'Recaudación', ayuda: 'Por fecha de aprobación, no de creación.', serie: 'recaudacion', modo: 'apilado', formato: 'moneda' },
			{ tipo: 'ranking', titulo: 'Recaudación por plan', ranking: 'recaudacionPorPlan', modo: 'barras', formato: 'moneda' },
			{ tipo: 'serie', titulo: 'Tasa de rechazo', serie: 'tasaRechazoPct', modo: 'linea', formato: 'porcentaje' },
			{ tipo: 'ranking', titulo: 'Pagos pendientes por antigüedad', ayuda: 'Estado de ahora.', ranking: 'pendientesPorAntiguedad', modo: 'barras', formato: 'entero' },
			{ tipo: 'ranking', titulo: 'Suscripciones vigentes por plan', ayuda: 'Estado de ahora.', ranking: 'vigentesPorPlan', modo: 'barras', formato: 'entero' },
			{ tipo: 'serie', titulo: 'Suscripciones nuevas', serie: 'altasSuscripciones', modo: 'linea', formato: 'entero' },
			{
				tipo: 'serie',
				titulo: 'Cancelaciones',
				ayuda: 'No se guarda cuándo se cancela: se cuentan por fecha de alta de la suscripción.',
				serie: 'cancelaciones',
				modo: 'linea',
				formato: 'entero',
			},
		],
	},
	soporte: {
		area: 'soporte',
		titulo: 'Soporte',
		descripcion: '¿Cuántos problemas hay y qué tan rápido se resuelven?',
		indicadores: [
			{ clave: 'ticketsCreados', titulo: 'Tickets creados', formato: 'entero' },
			{ clave: 'ticketsResueltos', titulo: 'Tickets resueltos', formato: 'entero' },
			{ clave: 'tiempoTomaPromedioMin', titulo: 'Hasta que lo toma un admin', formato: 'minutos', detalle: 'Promedio. Sin los tickets anteriores a este dato.' },
			{ clave: 'tiempoTomaP90Min', titulo: 'Hasta que lo toma (p90)', formato: 'minutos' },
			{ clave: 'tiempoResolucionPromedioMin', titulo: 'Tiempo de resolución', formato: 'minutos', detalle: 'Promedio' },
			{ clave: 'tiempoResolucionP90Min', titulo: 'Tiempo de resolución (p90)', formato: 'minutos' },
			{ clave: 'strikesGenerados', titulo: 'Strikes generados', formato: 'entero' },
			{ clave: 'tasaAnulacionStrikesPct', titulo: 'Strikes anulados', formato: 'porcentaje' },
			{ clave: 'bloqueos', titulo: 'Cuentas bloqueadas', formato: 'entero' },
			{ clave: 'desbloqueos', titulo: 'Cuentas desbloqueadas', formato: 'entero' },
			{ clave: 'accionesSoporte', titulo: 'Acciones de soporte', formato: 'entero' },
		],
		paneles: [
			{ tipo: 'serie', titulo: 'Tickets creados por categoría', serie: 'tickets', modo: 'apilado', formato: 'entero' },
			{ tipo: 'serie', titulo: 'Pendientes al final de cada día', ayuda: 'Abiertos o en chat.', serie: 'pendientesPorDia', modo: 'linea', formato: 'entero' },
			{ tipo: 'ranking', titulo: 'Tickets tomados por admin', ranking: 'tomadosPorAdmin', modo: 'tabla', formato: 'entero', columna: 'Tomados' },
			{ tipo: 'ranking', titulo: 'Tickets resueltos por admin', ranking: 'resueltosPorAdmin', modo: 'tabla', formato: 'entero', columna: 'Resueltos' },
			{ tipo: 'ranking', titulo: 'Acciones de soporte por tipo', ranking: 'accionesPorTipo', modo: 'barras', formato: 'entero' },
			{ tipo: 'ranking', titulo: 'Acciones de soporte por admin', ranking: 'accionesPorAdmin', modo: 'tabla', formato: 'entero', columna: 'Acciones' },
			{
				tipo: 'serie',
				titulo: 'Strikes',
				ayuda: 'Por fecha de generación y su estado actual.',
				serie: 'strikes',
				modo: 'apilado',
				formato: 'entero',
			},
			{ tipo: 'serie', titulo: 'Bloqueos y desbloqueos', serie: 'bloqueos', modo: 'linea', formato: 'entero' },
		],
	},
	flota: {
		area: 'flota',
		titulo: 'Flota',
		descripcion: '¿En qué estado están las bicis y las estaciones?',
		indicadores: [
			{ clave: 'bicicletas', titulo: 'Bicicletas', formato: 'entero', puntual: true },
			{ clave: 'bicicletasConViajes', titulo: 'Con viajes en el rango', formato: 'entero' },
			{ clave: 'bicicletasSinViajes', titulo: 'Sin ningún viaje', formato: 'entero' },
			{ clave: 'bicicletasParadas', titulo: 'Paradas', formato: 'entero', puntual: true, detalle: 'Sin viajes hace más de 14 días y fuera de un almacén' },
			{ clave: 'fallasReportadas', titulo: 'Fallas reportadas', formato: 'entero', detalle: 'Tickets de categoría bicicleta' },
			{ clave: 'movimientos', titulo: 'Traslados', formato: 'entero' },
			{ clave: 'bicisMovidas', titulo: 'Bicis trasladadas', formato: 'entero' },
			{ clave: 'docksMarcadosFueraServicio', titulo: 'Docks marcados fuera de servicio', formato: 'entero', detalle: 'Por soporte, en el rango' },
			{ clave: 'docksFueraServicio', titulo: 'Docks fuera de servicio', formato: 'entero', puntual: true },
		],
		paneles: [
			{ tipo: 'ranking', titulo: 'Bicis por estado', ayuda: 'Estado de ahora.', ranking: 'bicisPorEstado', modo: 'torta', formato: 'entero' },
			{ tipo: 'ranking', titulo: 'Bicis más usadas', ranking: 'usoPorBici', modo: 'tabla', formato: 'entero', columna: 'Viajes' },
			{ tipo: 'ranking', titulo: 'Bicis sin viajes en el rango', ranking: 'biciSinViajes', modo: 'tabla', formato: 'entero', columna: 'Viajes' },
			{
				tipo: 'ranking',
				titulo: 'Bicis paradas',
				ayuda: 'Días desde el último viaje. "—" es una bici que nunca viajó.',
				ranking: 'biciParadas',
				modo: 'tabla',
				formato: 'dias',
				columna: 'Sin viajar',
			},
			{ tipo: 'ranking', titulo: 'Fallas por bici', ranking: 'fallasPorBici', modo: 'tabla', formato: 'entero', columna: 'Tickets' },
			{ tipo: 'ranking', titulo: 'Ocupación por estación', ayuda: 'Docks ocupados sobre el total, ahora.', ranking: 'ocupacionPorEstacion', modo: 'barras', formato: 'porcentaje' },
			{ tipo: 'ranking', titulo: 'Docks fuera de servicio por estación', ranking: 'docksFueraServicioPorEstacion', modo: 'tabla', formato: 'entero', columna: 'Docks' },
			{ tipo: 'serie', titulo: 'Traslados', serie: 'movimientos', modo: 'linea', formato: 'entero' },
			{ tipo: 'serie', titulo: 'Bicis trasladadas', serie: 'bicisMovidas', modo: 'barras', formato: 'entero' },
			{ tipo: 'ranking', titulo: 'Stock por almacén', ranking: 'stockPorAlmacen', modo: 'barras', formato: 'entero' },
		],
	},
	usuarios: {
		area: 'usuarios',
		titulo: 'Usuarios',
		descripcion: '¿Cuántos usuarios hay, cuántos usan el sistema y cuántos pagan?',
		indicadores: [
			{ clave: 'registros', titulo: 'Registros', formato: 'entero' },
			{ clave: 'usuariosActivos', titulo: 'Usuarios activos', formato: 'entero', detalle: 'Con al menos un viaje en el rango' },
			{ clave: 'viajesPorUsuarioActivo', titulo: 'Viajes por usuario activo', formato: 'decimal' },
			{ clave: 'clientesActivos', titulo: 'Clientes activos', formato: 'entero', puntual: true },
			{ clave: 'conPlanVigentePct', titulo: 'Con plan vigente', formato: 'porcentaje', puntual: true, detalle: 'Sobre los clientes activos' },
		],
		paneles: [
			{ tipo: 'serie', titulo: 'Registros', serie: 'registros', modo: 'linea', formato: 'entero' },
			{ tipo: 'serie', titulo: 'Usuarios activos', serie: 'usuariosActivos', modo: 'linea', formato: 'entero' },
			{ tipo: 'ranking', titulo: 'Recurrencia', ayuda: 'Cuántos usuarios activos hicieron cada cantidad de viajes.', ranking: 'recurrencia', modo: 'barras', formato: 'entero' },
			{ tipo: 'ranking', titulo: 'Top usuarios', ayuda: 'Por cantidad de viajes. Muestra datos personales.', ranking: 'topUsuarios', modo: 'tabla', formato: 'entero', columna: 'Viajes' },
			{ tipo: 'ranking', titulo: 'Usuarios con strikes activos', ayuda: 'Muestra datos personales.', ranking: 'usuariosConStrikes', modo: 'tabla', formato: 'entero', columna: 'Strikes' },
			{ tipo: 'ranking', titulo: 'Usuarios por rol', ranking: 'usuariosPorRol', modo: 'tabla', formato: 'entero', columna: 'Usuarios' },
		],
	},
};
