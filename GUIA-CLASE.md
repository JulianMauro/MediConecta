# Probar PeopleBikes en clase (PC + hotspot del celular)

La app corre en Docker en tu PC; los alumnos entran desde el navegador de su celular, conectados al mismo hotspot.

## Pasos

1. **Conectá la PC al hotspot de tu celular** (por Wi-Fi). Los alumnos se conectan al mismo hotspot.
2. **Creá el `.env`**: copiá `.env.example` como `.env` y cambiá las contraseñas. Sobre todo `ADMIN_PASSWORD`: los alumnos van a tener la app abierta y la clave por defecto está en el README. Para la clase poné también `LOGIN_MAX_INTENTOS=50`.
3. **Levantá todo**, desde la carpeta del repo:
   ```
   docker compose up -d --build
   ```
   La primera vez tarda varios minutos. Está lista cuando `docker compose ps` muestra `mediconecta-frontend` en `Up`. En la PC probá `http://localhost`.
4. **Averiguá la IP de la PC en el hotspot**:
   - Windows: `ipconfig` → "Adaptador de LAN inalámbrica Wi-Fi" → "Dirección IPv4".
   - Mac: `ipconfig getifaddr en0` · Linux: `hostname -I`
   
   Suele ser `192.168.43.x` (Android) o `172.20.10.x` (iPhone).
5. **Abrí el puerto en el firewall** (Windows). En PowerShell como administrador:
   ```
   New-NetFirewallRule -DisplayName "PeopleBikes clase" -Direction Inbound -Protocol TCP -LocalPort 80,443 -Action Allow
   ```
   (Si Windows muestra un cartel para Docker, permití redes privadas **y públicas**: el hotspot suele quedar como red pública.)
6. **Pasales la dirección con https**: `https://LA-IP` (por ejemplo `https://192.168.43.57`). Con `https` pueden escanear el QR con la cámara.

   La primera vez el celular avisa que la conexión no es privada: el certificado lo genera la app y ningún navegador lo conoce. Es esperable en una red local. Cada alumno lo acepta una vez:
   - **Android (Chrome)**: "Configuración avanzada" → "Ir a LA-IP (sitio no seguro)".
   - **iPhone (Safari)**: "Mostrar detalles" → "visitar este sitio web" → "Visitar sitio web".

   Después, al tocar "Escanear el QR de la bici", el navegador pide permiso para la cámara: **Permitir**.

   Si alguien no puede aceptar el aviso, `http://LA-IP` también funciona, pero sin cámara: se tipea el código de la bici.
7. **Cargá los datos de la clase**, desde la carpeta del repo:
   ```
   node docker/datos-clase.mjs
   ```
   Crea 4 estaciones con 10 anclajes, 20 bicis (`BICI-001` a `BICI-020`, 5 por estación) y la membresía "Plan Clase" (100 viajes por día, sin espera, $0). Usa el admin del `.env`. Si ya estaban cargados no duplica nada.
8. **Cada alumno**: se registra → Planes → contrata "Plan Clase" → Mi cuenta → Pagar → Inicio → código de la bici.

Si se corta el hotspot y la IP cambia, no hay que reconstruir nada: solo pasar la nueva dirección.

## Limitaciones

- **Cámara / escanear QR**: el navegador solo da la cámara en `https` o en `localhost`. Por eso la dirección para la clase es `https://LA-IP` (paso 6). Por `http://` la app avisa y se tipea el código (por ejemplo `BICI-001`).
- **Mapa**: necesita internet y una key de Google Maps que permita la dirección `http://LA-IP/*`. Sin eso el mapa muestra un aviso y el resto funciona.

## Si los alumnos no pueden entrar

1. Desde tu propio celular (en el hotspot) abrí `http://LA-IP`. Si no carga: firewall (paso 5) o IP equivocada.
2. Si a vos te anda y a ellos no: algunos celulares u operadoras **aíslan a los dispositivos del hotspot** entre sí. Probá con otro celular como hotspot, con la "zona con cobertura inalámbrica móvil" de Windows, o con el Wi-Fi del aula.
3. Si el puerto 80 o el 443 están ocupados en la PC: en el `.env` poné `PUERTO_WEB=8081` y/o `PUERTO_WEB_HTTPS=8443`, `docker compose up -d`, abrí esos puertos en el firewall y la dirección pasa a ser `https://LA-IP:8443`.
4. Si la cámara no abre: que la dirección empiece con `https://`, y que el permiso de cámara del navegador no haya quedado en "Bloquear" (candado de la barra de direcciones → Permisos).

## Opcional: túnel https (entrar sin el hotspot y sin el aviso del certificado)

Con [cloudflared](https://developers.cloudflare.com/cloudflare-one/connections/connect-networks/downloads/) instalado:
```
cloudflared tunnel --url http://localhost:80
```
Te da una dirección `https://....trycloudflare.com` que anda desde cualquier lugar con internet, con cámara. Cerrala al terminar la clase: mientras está abierta, cualquiera con el link puede entrar.
