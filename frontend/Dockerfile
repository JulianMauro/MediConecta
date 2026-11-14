# ============================================================
# Etapa 1: compilacion del front (Vite -> archivos estaticos)
# ============================================================
FROM node:22-alpine AS build
WORKDIR /app

# Primero solo los package*.json: si no cambian, Docker reutiliza la capa con
# las dependencias ya instaladas y el build siguiente es mucho mas rapido.
COPY package.json package-lock.json ./
RUN npm ci

COPY . .

# URL de la API VACIA a proposito: el front pide "/api/..." al mismo servidor que
# lo sirvio, y nginx (ver nginx.conf) lo reenvia al backend. Asi la app no lleva
# ninguna IP escrita y funciona igual desde la PC, desde un celular de la red o
# detras de un tunel. Con "http://localhost:8080" (el default del codigo) un
# celular intentaria hablar con SI MISMO y nada cargaria.
ARG VITE_API_URL=""
ARG VITE_GOOGLE_MAPS_API_KEY=""
ENV VITE_API_URL=$VITE_API_URL \
    VITE_GOOGLE_MAPS_API_KEY=$VITE_GOOGLE_MAPS_API_KEY

RUN npm run build

# ============================================================
# Etapa 2: nginx sirve los estaticos y reenvia /api al backend
# ============================================================
FROM nginx:1.27-alpine

# Certificado autofirmado para servir por https (la camara del celular solo anda en
# https). Se genera al construir la imagen: es para probar en una red local, no para
# publicar en internet. Ningun navegador lo reconoce, por eso avisa la primera vez.
RUN apk add --no-cache openssl \
	&& openssl req -x509 -nodes -newkey rsa:2048 -days 825 \
		-keyout /etc/nginx/clase.key -out /etc/nginx/clase.crt \
		-subj "/CN=PeopleBikes clase" \
	&& apk del openssl

# nginx.conf: clase / PC (https con el certificado de arriba).
# nginx.prod.conf: produccion, detras de Caddy (docker-compose.prod.yml lo elige).
ARG NGINX_CONF=nginx.conf
COPY ${NGINX_CONF} /etc/nginx/conf.d/default.conf
COPY nginx-headers.conf /etc/nginx/snippets/headers.conf
COPY --from=build /app/dist /usr/share/nginx/html
EXPOSE 80 443
