package com.mediconecta.modulos.notificacion.entity;


public enum TipoNotificacion {

	TIEMPO_EXTRA,
	STRIKE,
	BLOQUEO,
	/** Algo que hizo un admin desde un ticket (cerrar el viaje, anular un strike, desbloquear...). */
	SOPORTE,
	/** Su plan vence en pocos dias. Lo manda el job de vencimientos. */
	PLAN_POR_VENCER,
	/** Su plan llego a su fecha de fin y paso a VENCIDA. */
	PLAN_VENCIDO,
	/** Termino un viaje. La manda el suscriptor del topico viaje.eventos. */
	VIAJE_FINALIZADO
}
