package com.mediconecta.modulos.migracion.dto;


/**
 * Un problema del archivo, con la ruta al dato (ej. "bicicletas[12].codigo").
 *
 * El mensaje nunca repite el valor: el archivo trae emails, DNIs y hashes, y este
 * reporte se muestra en pantalla y puede terminar en un log o una captura.
 */
public record ErrorMigracion(String ruta, String mensaje) {
}
