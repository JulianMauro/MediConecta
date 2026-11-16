# Cierra la app a la red: apaga y borra el contenedor "red". La app sigue andando en
# esta PC (http://localhost) y nada queda escuchando hacia afuera.

Set-Location -Path $PSScriptRoot

docker compose --profile red rm -sf red
Write-Host ""
Write-Host "Red CERRADA: la app solo se alcanza desde esta PC." -ForegroundColor Yellow
