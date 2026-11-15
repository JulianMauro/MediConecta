package com.mediconecta.modulos.pago.entity;

public enum ResultadoWebhook {

	/** Llego y todavia no se termino de procesar (o el proceso se cayo en el medio). */
	RECIBIDO,
	/** Se consulto a MP y se aplico. */
	PROCESADO,
	/** No era un pago, o el pago no se pudo confirmar (rechazado, pendiente, monto distinto...). */
	IGNORADO,
	/** La firma x-signature no coincide: se rechazo con 401. */
	FIRMA_INVALIDA,
	/** Fallo al procesarlo (ej. la API de MP no respondio): MP lo reintenta, y desde el panel se puede reprocesar. */
	ERROR
}
