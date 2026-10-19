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
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html
EXPOSE 80
