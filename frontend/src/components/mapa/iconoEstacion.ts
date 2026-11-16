/**
 * Ícono de una estación para el mapa: un recuadro con las rayas del fondo psicodélico de la
 * app (congeladas: es una "foto" del patrón, no se anima), una bicicleta adentro y, abajo, la
 * cantidad de bicis disponibles.
 *
 * Se dibuja como SVG y se entrega como data-URL: Google Maps lo usa como imagen del marcador
 * y no hace falta ningún archivo ni pedido extra. Se arma una vez por combinación de
 * (cantidad, seleccionada) y se reutiliza.
 */

/** Los seis colores del fondo "rayas" (ver --rayas-1..6 en tokens.css). */
const RAYAS = ['#ff6347', '#ff1493', '#8a2be2', '#00bfff', '#ff4500', '#32cd32'];

const ANCHO = 64;
const ALTO = 90;

function svg(bicis: number, seleccionada: boolean): string {
	const [c1, c2, c3, c4, c5, c6] = RAYAS;
	const sinBicis = bicis <= 0;
	// Aro lila alrededor cuando es la estación elegida.
	const aro = seleccionada
		? `<rect x="1" y="1" width="62" height="62" rx="17" fill="none" stroke="#d6b4ff" stroke-width="3"/>`
		: '';
	return `<svg xmlns="http://www.w3.org/2000/svg" width="${ANCHO}" height="${ALTO}" viewBox="0 0 ${ANCHO} ${ALTO}">
<defs>
<!-- Mismas paradas que el gradiente diagonal de la app, repetido en diagonal. -->
<linearGradient id="r" gradientUnits="userSpaceOnUse" x1="0" y1="0" x2="26" y2="26" spreadMethod="repeat">
<stop offset="0" stop-color="${c1}"/><stop offset=".25" stop-color="${c1}"/>
<stop offset=".25" stop-color="${c2}"/><stop offset=".5" stop-color="${c3}"/>
<stop offset=".5" stop-color="${c4}"/><stop offset=".75" stop-color="${c5}"/>
<stop offset=".75" stop-color="${c6}"/><stop offset="1" stop-color="${c1}"/>
</linearGradient>
<filter id="s" x="-20%" y="-20%" width="140%" height="150%"><feDropShadow dx="0" dy="2" stdDeviation="2" flood-opacity=".45"/></filter>
</defs>
<g filter="url(#s)">
<rect x="3" y="3" width="58" height="58" rx="16" fill="url(#r)"/>
<rect x="3" y="3" width="58" height="58" rx="16" fill="none" stroke="#0f121a" stroke-opacity=".55" stroke-width="1.5"/>
<!-- bicicleta: contorno oscuro debajo y trazo blanco encima, para que se lea sobre las rayas -->
<g fill="none" stroke-linecap="round" stroke-linejoin="round">
<g stroke="#0f121a" stroke-width="7.2">
<circle cx="20" cy="37" r="8.5"/><circle cx="44" cy="37" r="8.5"/>
<path d="M20 37 L30 37 L38 23 L26 23 Z M26 23 L30 37 M38 23 L44 37"/>
<path d="M22.5 20 L29.5 20 M35 19 L41 19"/>
</g>
<g stroke="#ffffff" stroke-width="3">
<circle cx="20" cy="37" r="8.5"/><circle cx="44" cy="37" r="8.5"/>
<path d="M20 37 L30 37 L38 23 L26 23 Z M26 23 L30 37 M38 23 L44 37"/>
<path d="M22.5 20 L29.5 20 M35 19 L41 19"/>
</g>
</g>
<!-- número de bicis disponibles -->
<rect x="14" y="62" width="36" height="24" rx="12" fill="${sinBicis ? '#ffd0d0' : '#ffffff'}"/>
<text x="32" y="79.2" text-anchor="middle" font-family="Manrope, Segoe UI, Arial, sans-serif" font-size="16" font-weight="800" fill="${sinBicis ? '#7a1f1f' : '#1b1030'}">${bicis}</text>
${aro}
</g>
</svg>`;
}

const cache = new Map<string, google.maps.Icon>();

/** Ícono listo para `marker.setIcon`. La punta inferior central queda sobre la ubicación. */
export function iconoEstacion(bicis: number, seleccionada: boolean): google.maps.Icon {
	const clave = `${bicis}|${seleccionada}`;
	let icono = cache.get(clave);
	if (!icono) {
		const escala = seleccionada ? 1.2 : 1;
		icono = {
			url: `data:image/svg+xml;charset=UTF-8,${encodeURIComponent(svg(bicis, seleccionada))}`,
			scaledSize: new google.maps.Size(ANCHO * escala, ALTO * escala),
			anchor: new google.maps.Point((ANCHO * escala) / 2, ALTO * escala - 2),
		};
		cache.set(clave, icono);
	}
	return icono;
}
