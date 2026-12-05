# Simulador del sistema legado (SOAP). Sin dependencias: solo Node.
FROM node:22-alpine
WORKDIR /app
COPY . .
USER node
EXPOSE 8090
CMD ["node", "servidor.mjs"]
