# Subir PeopleBikes a un servidor

Todo corre en Docker con `docker-compose.prod.yml`: Postgres, ActiveMQ, el backend, el nginx del front y **Caddy** adelante, que saca solo el certificado HTTPS de Let's Encrypt. Desde afuera solo están abiertos los puertos 80 y 443.

```
Internet ──https──> Caddy ──> nginx (front + /api) ──> backend ──> postgres
                    :443                                        └──> activemq
```

Para la clase con hotspot sigue estando `docker-compose.yml` ([GUIA-CLASE.md](GUIA-CLASE.md)). Este es otro archivo y no lo reemplaza.

## Qué hosting usar

La app son 5 contenedores, y uno es un broker JMS con datos persistentes. Lo más simple y barato es un **VPS con Docker**: se sube tal cual está. En las plataformas tipo Render o Railway cada servicio se cobra aparte y ActiveMQ no tiene soporte nativo.

| Opción | Costo aprox. | Comentario |
|---|---|---|
| **DigitalOcean** + [GitHub Student Pack](https://education.github.com/pack) | USD 200 de crédito para estudiantes | Droplet Ubuntu de 2 GB (con swap, ver paso 3) o de 4 GB. Panel simple. **Recomendado para el TP.** |
| **Hetzner Cloud** CX22 | ~EUR 4-5/mes | 4 GB de RAM: el mejor precio. A veces pide verificar identidad. |
| **Azure for Students** | USD 100 de crédito, sin tarjeta | Una VM B2s con Ubuntu sirve igual. |
| **Oracle Cloud Always Free** | Gratis | VM ARM de hasta 24 GB, pero el alta y la disponibilidad suelen ser complicadas. |

Requisitos mínimos: **Ubuntu 22.04/24.04, 2 GB de RAM + 2 GB de swap** (mejor 4 GB) y 25 GB de disco. Los límites de memoria del compose suman ~1,8 GB.

## Paso a paso

### 1. Dominio
Hace falta un nombre que apunte a la IP del servidor: Let's Encrypt no da certificados para una IP pelada, y sin HTTPS no anda la cámara del QR.
- **Dominio propio:** un registro **A** con la IP del servidor (ej. `peoplebikes.tudominio.com`).
- **Sin dominio, gratis:** `IP-con-guiones.sslip.io` (si la IP es `203.0.113.10`, el dominio es `203-0-113-10.sslip.io`). Funciona sin configurar nada. Otra opción es un subdominio de [duckdns.org](https://www.duckdns.org).

### 2. Docker y firewall (en el servidor, por SSH)
```bash
curl -fsSL https://get.docker.com | sh
sudo ufw allow OpenSSH && sudo ufw allow 80 && sudo ufw allow 443 && sudo ufw --force enable
```

### 3. Swap (solo si el servidor tiene 2 GB)
El build de Maven más los cinco contenedores no entran en 2 GB sin swap.
```bash
sudo fallocate -l 2G /swapfile && sudo chmod 600 /swapfile && sudo mkswap /swapfile && sudo swapon /swapfile
echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab
```

### 4. Código y configuración
```bash
sudo git clone https://github.com/JulianMauro/MediConecta.git /opt/peoplebikes
cd /opt/peoplebikes
sudo git checkout <la-branch-a-desplegar>
sudo cp .env.prod.example .env
```
Completá el `.env` (`sudo nano .env`). Los secretos se generan así:
```bash
openssl rand -hex 24                   # POSTGRES_PASSWORD y ACTIVEMQ_PASSWORD
openssl rand -base64 64 | tr -d '\n'   # JWT_SECRET
```
Si falta una variable obligatoria, `docker compose` dice cuál. Si quedó un valor de desarrollo (por ejemplo `admin1234`), el backend no arranca y explica por qué en el log.

### 5. Levantar
```bash
sudo docker compose -f docker-compose.prod.yml up -d --build
sudo docker compose -f docker-compose.prod.yml ps
```
El primer build tarda varios minutos. Cuando todo está `healthy`, entrá a `https://TU-DOMINIO`. Caddy pide el certificado en el primer acceso, así que la primera carga puede tardar unos segundos.

### 6. Cargar datos (desde tu PC)
El backend no está publicado: el script entra por el dominio, igual que el navegador.
```bash
API=https://TU-DOMINIO/api ADMIN_EMAIL=... ADMIN_PASSWORD=... node docker/datos-clase.mjs
```

### 7. Mercado Pago (opcional)
1. Completá `MP_ACCESS_TOKEN` y `MP_WEBHOOK_SECRET` en el `.env` (ver [PASARELA-MERCADOPAGO.md](PASARELA-MERCADOPAGO.md)). Con el token cargado, la clave del webhook es obligatoria.
2. En el panel de MP → Webhooks, cargá `https://TU-DOMINIO/api/pagos/webhook/mercadopago` con el evento **Pagos**. Con dominio público no hace falta túnel.
3. `sudo docker compose -f docker-compose.prod.yml up -d backend`

## Operación

| Para | Comando (en `/opt/peoplebikes`) |
|---|---|
| Actualizar a la última versión | `sudo git pull && sudo docker compose -f docker-compose.prod.yml up -d --build` |
| Aplicar un cambio del `.env` | `sudo docker compose -f docker-compose.prod.yml up -d` |
| Ver logs del backend | `sudo docker compose -f docker-compose.prod.yml logs -f backend` |
| Backup de la base | `sudo sh docker/backup-db.sh` (deja `backups/*.sql.gz`) |
| Backup automático diario | ver el comentario al principio de `docker/backup-db.sh` |

Los datos viven en volúmenes de Docker: sobreviven a reinicios y a rebuilds. **Nunca** uses `docker compose down -v` en el servidor, porque borra la base.

Los backups quedan en el mismo servidor. Si el servidor se pierde, se pierden con él: bajá uno de vez en cuando (`scp`) o activá los snapshots del proveedor.

## Probar el stack de producción en tu PC

Con un dominio de mentira y un certificado firmado por el propio Caddy, en otros puertos para no chocar con el compose de la clase:

1. En un `.env` aparte poné `DOMINIO=peoplebikes.test`, `PUERTO_HTTP=8090` y `PUERTO_HTTPS=8453`, más el resto de las variables obligatorias.
2. Usá un Caddyfile con `local_certs` en el bloque global, montado con un override del servicio `caddy`.
3. Entrá con:
   ```bash
   curl -k --resolve peoplebikes.test:8453:127.0.0.1 https://peoplebikes.test:8453
   ```

`localhost` no sirve como dominio porque el perfil `prod` lo rechaza a propósito.

## Qué se endureció respecto del compose de la clase

- **Puertos:** solo Caddy publica puertos. Postgres, ActiveMQ, el backend y pgAdmin (que acá no existe) no son accesibles desde internet.
- **ActiveMQ con contraseña de verdad:** la imagen ignora `ACTIVEMQ_ADMIN_LOGIN/PASSWORD`, que son las que usa `docker-compose.yml`. Por eso en la clase el broker acepta conexiones sin clave y la consola queda en `admin/admin`. Acá se usan las variables que la imagen sí lee.
- **IP real del cliente:** detrás de Caddy, nginx toma la IP real del `X-Forwarded-For` que pone Caddy. Si no, el límite de intentos de login bloquearía a todos los usuarios juntos. La IP que invente un cliente se descarta.
- **Headers de seguridad:** HSTS, `nosniff`, `X-Frame-Options` y `Permissions-Policy` (cámara y ubicación solo para el sitio).
- **Perfil `prod`:** no muestra stacktraces y no arranca con secretos de ejemplo, con CORS en `localhost` ni con Mercado Pago sin la clave del webhook.

**Deuda conocida:** el esquema de la base se crea con `ddl-auto=update`. Para un sistema real habría que pasar a migraciones con Flyway.
