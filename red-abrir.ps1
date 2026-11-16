# Abre la app a la red local: levanta el contenedor "red" (https en el puerto 443).
# Para cerrarla: .\red-cerrar.ps1  (o simplemente apagar ese contenedor).
#
# Antes: Docker corriendo y la app levantada (docker compose up -d).
# Windows puede preguntar por el Firewall la primera vez: permitir en redes privadas.

Set-Location -Path $PSScriptRoot

docker compose --profile red up -d --build red
if ($LASTEXITCODE -ne 0) {
	Write-Host "No se pudo abrir la red. Esta Docker corriendo y la app levantada?" -ForegroundColor Red
	exit 1
}

# IP de esta PC en la red local (se descartan las virtuales de Docker/WSL).
$ips = Get-NetIPAddress -AddressFamily IPv4 |
	Where-Object { $_.IPAddress -notmatch '^(127\.|169\.254\.|192\.168\.56\.)' -and $_.InterfaceAlias -notmatch 'vEthernet|Loopback|WSL|Docker|VirtualBox|VMware|Host-Only' } |
	Select-Object -ExpandProperty IPAddress

Write-Host ""
Write-Host "App ABIERTA a la red local. Desde otro dispositivo de la misma red:" -ForegroundColor Green
foreach ($ip in $ips) { Write-Host "    https://$ip" }
Write-Host ""
Write-Host "El navegador avisa que la conexion no es privada (certificado propio):"
Write-Host "Avanzado > Continuar. Es una sola vez por dispositivo."
Write-Host "Para cerrar:  .\red-cerrar.ps1"
