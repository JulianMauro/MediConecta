# Contenedor "red": la unica puerta de la app hacia la red local. Existe solo mientras
# esta encendido; si se apaga (red-cerrar.ps1) la app deja de ser alcanzable desde otros
# dispositivos y vuelve a quedar solo en esta PC.
FROM nginx:1.27-alpine

# Certificado autofirmado: la camara del celular (escanear el QR) solo anda en paginas
# https. Ningun navegador lo reconoce, por eso cada celular avisa la primera vez.
# Es para probar en una red local, no para publicar en internet.
RUN apk add --no-cache openssl \
	&& openssl req -x509 -nodes -newkey rsa:2048 -days 825 \
		-keyout /etc/nginx/red.key -out /etc/nginx/red.crt \
		-subj "/CN=PeopleBikes red local" \
	&& apk del openssl

COPY nginx.conf /etc/nginx/conf.d/default.conf
EXPOSE 443
