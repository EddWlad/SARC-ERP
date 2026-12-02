# Ensayo local alternativo para Windows: Nginx desechable y un backend ficticio, sin destinos de produccion.
$ErrorActionPreference = 'Stop'
$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot '../..')).Path
$testRoot = Join-Path $repoRoot ('sarc-bakend/target/qa014-nginx-' + [guid]::NewGuid().ToString('N'))
$conf = Join-Path $testRoot 'conf'
$cert = Join-Path $testRoot 'certs/live/192.0.2.10'
$flags = Join-Path $testRoot 'flags'
$front = Join-Path $testRoot 'front'
$maintenance = Join-Path $testRoot 'maintenance'
foreach ($dir in @($conf, $cert, $flags, $front, $maintenance)) { New-Item -ItemType Directory -Path $dir -Force | Out-Null }
$utf8 = [System.Text.UTF8Encoding]::new($false)
$config = [System.IO.File]::ReadAllText((Join-Path $repoRoot 'deploy/nginx/sarc.conf.template')).Replace('<IP_PUBLICA>', '192.0.2.10')
[System.IO.File]::WriteAllText((Join-Path $conf 'sarc.conf'), $config, $utf8)
[System.IO.File]::WriteAllText((Join-Path $conf 'stub.conf'), "server { listen 127.0.0.1:8080; location /api/ { return 200 'API-TEST'; } }`n", $utf8)
[System.IO.File]::WriteAllText((Join-Path $front 'index.html'), 'QA FRONTEND', $utf8)
Copy-Item -LiteralPath (Join-Path $repoRoot 'deploy/nginx/maintenance.html') -Destination $maintenance
$openssl = 'C:\Program Files\Git\usr\bin\openssl.exe'
# Windows PowerShell 5.1 convierte en error lo que openssl escribe en stderr (su avance); se tolera solo en esta llamada.
$previousPreference = $ErrorActionPreference
$ErrorActionPreference = 'Continue'
& $openssl req -x509 -newkey rsa:2048 -nodes -days 1 -subj '/CN=192.0.2.10' -keyout (Join-Path $cert 'privkey.pem') -out (Join-Path $cert 'fullchain.pem') 2>$null
$opensslExit = $LASTEXITCODE
$ErrorActionPreference = $previousPreference
if ($opensslExit -ne 0) { throw 'No se pudo generar el certificado sintetico' }
$listener = [System.Net.Sockets.TcpListener]::new([System.Net.IPAddress]::Loopback, 0)
$listener.Start()
$port = $listener.LocalEndpoint.Port
$listener.Stop()
$name = 'sarc-qa014-' + [guid]::NewGuid().ToString('N')
try {
  docker run -d --name $name -p "127.0.0.1:${port}:443" `
    --mount "type=bind,src=$conf,dst=/etc/nginx/conf.d,readonly" `
    --mount "type=bind,src=$(Join-Path $testRoot 'certs'),dst=/etc/letsencrypt,readonly" `
    --mount "type=bind,src=$flags,dst=/var/lib/sarc" `
    --mount "type=bind,src=$front,dst=/opt/sarc/current/frontend,readonly" `
    --mount "type=bind,src=$maintenance,dst=/opt/sarc/maintenance,readonly" nginx:stable | Out-Null
  if ($LASTEXITCODE -ne 0) { throw 'No se pudo iniciar el contenedor Nginx de prueba' }
  Start-Sleep -Seconds 2
  docker exec $name nginx -t
  if ($LASTEXITCODE -ne 0) { throw 'La configuracion Nginx no es valida' }
  $url = "https://127.0.0.1:$port"
  $before = & curl.exe -sk --noproxy '*' -o NUL -w '%{http_code}' -X POST "$url/api/v1/energy/imports/x/confirm"
  [System.IO.File]::WriteAllText((Join-Path $flags 'energy-write-pause.flag'), 'pause', $utf8)
  $read = & curl.exe -sk --noproxy '*' -o NUL -w '%{http_code}' "$url/api/v1/energy/imports"
  $import = & curl.exe -sk --noproxy '*' -o NUL -w '%{http_code}' -X POST "$url/api/v1/energy/imports/x/confirm"
  $retry = & curl.exe -sk --noproxy '*' -o NUL -w '%{http_code}' -X POST "$url/api/v1/energy/imports/x/retry"
  $link = & curl.exe -sk --noproxy '*' -o NUL -w '%{http_code}' -X POST "$url/api/v1/energy/sessions/link-pending"
  $review = & curl.exe -sk --noproxy '*' -o NUL -w '%{http_code}' -X POST "$url/api/v1/energy/physical-reviews/x/decision"
  $other = & curl.exe -sk --noproxy '*' -o NUL -w '%{http_code}' -X POST "$url/api/v1/other"
  docker restart $name | Out-Null
  if ($LASTEXITCODE -ne 0) { throw 'No se pudo reiniciar el contenedor de prueba' }
  Start-Sleep -Seconds 2
  $afterRestart = & curl.exe -sk --noproxy '*' -o NUL -w '%{http_code}' -X POST "$url/api/v1/energy/imports/x/confirm"
  if ($before -ne '200' -or $read -ne '200' -or $import -ne '503' -or $retry -ne '503' -or $link -ne '503' -or $review -ne '503' -or $other -ne '200' -or $afterRestart -ne '503') {
    throw "Resultado inesperado: before=$before read=$read import=$import retry=$retry link=$link review=$review other=$other"
  }
  Write-Output "Pausa Nginx verificada: lectura=$read, confirmacion=$import, reintento=$retry, vinculacion=$link, revision=$review, otra-api=$other, tras-reinicio=$afterRestart"
} finally {
  docker rm -f $name 2>$null | Out-Null
}
