# Fonctions communes aux scenarios (texte sans accents : PowerShell 5.1 lit mal l'UTF-8)
$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
$Root = Split-Path $PSScriptRoot -Parent
$Secret = if ($env:JWT_SECRET) { $env:JWT_SECRET } else { 'ticketflash-secret-de-dev-a-changer-32c' }
$Port = 8080
$EnvFile = Join-Path $Root '.env'
if (Test-Path $EnvFile) {
    foreach ($line in Get-Content $EnvFile) {
        if ($line -match '^GATEWAY_PORT=(\d+)') { $Port = $Matches[1] }
        if ($line -match '^JWT_SECRET=(.+)') { $Secret = $Matches[1] }
    }
}
$Gateway = "http://localhost:$Port"

function Write-Step($text) { Write-Host "`n== $text" -ForegroundColor Cyan }
function Write-Info($text) { Write-Host "   $text" }

# Verifie un resultat ; arrete le script au premier echec
function Assert-That($condition, $text) {
    if ($condition) { Write-Host "   [OK] $text" -ForegroundColor Green }
    else { Write-Host "   [ECHEC] $text" -ForegroundColor Red; exit 1 }
}

# Attend qu'une condition devienne vraie
function Wait-Until([scriptblock]$condition, $text, $seconds = 30) {
    $end = (Get-Date).AddSeconds($seconds)
    while ((Get-Date) -lt $end) {
        if (& $condition) { Assert-That $true $text; return }
        Start-Sleep -Milliseconds 500
    }
    Assert-That $false "$text (attendu en moins de $seconds s)"
}

function ConvertTo-Base64Url([byte[]]$bytes) {
    [Convert]::ToBase64String($bytes).TrimEnd('=').Replace('+', '-').Replace('/', '_')
}

# Fabrique un JWT de demo, valable 1 heure (en production : un serveur d'identite)
function New-Token($user, [string[]]$roles = @()) {
    $utf8 = [Text.Encoding]::UTF8
    $exp = [DateTimeOffset]::UtcNow.AddHours(1).ToUnixTimeSeconds()
    $rolesJson = ($roles | ForEach-Object { '"' + $_ + '"' }) -join ','
    $header = ConvertTo-Base64Url $utf8.GetBytes('{"alg":"HS256","typ":"JWT"}')
    $claims = ConvertTo-Base64Url $utf8.GetBytes("{`"sub`":`"$user`",`"roles`":[$rolesJson],`"exp`":$exp}")
    $hmac = New-Object Security.Cryptography.HMACSHA256 (, $utf8.GetBytes($Secret))
    $signature = ConvertTo-Base64Url $hmac.ComputeHash($utf8.GetBytes("$header.$claims"))
    "$header.$claims.$signature"
}

# Appelle l'API par la gateway. Renvoie Code et Body, meme pour une erreur 4xx ou 5xx.
function Invoke-Api($method, $path, $user, $body, [string[]]$roles = @()) {
    $headers = @{}
    if ($user) { $headers['Authorization'] = 'Bearer ' + (New-Token $user $roles) }
    if ($method -eq 'POST') { $headers['Idempotency-Key'] = [Guid]::NewGuid().ToString() }
    $params = @{ Method = $method; Uri = "$Gateway$path"; Headers = $headers; UseBasicParsing = $true; TimeoutSec = 15 }
    if ($body) { $params.Body = ($body | ConvertTo-Json -Compress); $params.ContentType = 'application/json' }
    try {
        $answer = Invoke-WebRequest @params
        $code = [int]$answer.StatusCode; $text = $answer.Content
    } catch [Net.WebException] {
        if (-not $_.Exception.Response) { throw "Gateway injoignable sur $Gateway : docker compose up -d ?" }
        $code = [int]$_.Exception.Response.StatusCode
        $text = (New-Object IO.StreamReader $_.Exception.Response.GetResponseStream()).ReadToEnd()
    }
    $json = $null
    if ($text) { try { $json = $text | ConvertFrom-Json } catch { $json = $text } }
    [pscustomobject]@{ Code = $code; Body = $json }
}

# Cree un spectacle et attend que booking connaisse ses places. Renvoie showId et les places.
function New-Show($title, $seatsPerRow = 5) {
    $show = Invoke-Api POST '/api/shows' 'olivia' @{
        title = $title; venue = 'Stade'; startsAt = (Get-Date).ToUniversalTime().AddDays(30).ToString('yyyy-MM-ddTHH:mm:ssZ')
        price = 60.00; rows = 1; seatsPerRow = $seatsPerRow } @('ORGANIZER')
    Assert-That ($show.Code -eq 201) "spectacle $($show.Body.id) cree avec $seatsPerRow places a 60 EUR"
    $seats = (Invoke-Api GET "/api/shows/$($show.Body.id)/seats").Body.content
    Wait-Until { (Invoke-Sql booking "SELECT COUNT(*) FROM seat WHERE show_id = $($show.Body.id)") -eq $seatsPerRow } 'booking a recu ShowPublished'
    [pscustomobject]@{ Id = $show.Body.id; Seats = $seats }
}

function Get-SeatStatus($showId, $seatId) {
    ((Invoke-Api GET "/api/shows/$showId/seats?size=500").Body.content | Where-Object { $_.id -eq $seatId }).status
}

function Invoke-Compose { docker compose --project-directory $Root @args }

# Lecture directe d'une base, pour verifier la demo
function Invoke-Sql($database, $sql) {
    Invoke-Compose exec -T -e MYSQL_PWD=ticket "$database-db" mysql --default-character-set=utf8mb4 -uticket -N -B -r $database -e $sql
}

function Get-QueueSize($queue) {
    $line = Invoke-Compose exec -T rabbitmq rabbitmqctl -q list_queues name messages | Where-Object { $_ -match "^$([regex]::Escape($queue))\s" }
    [int]($line -split '\s+')[1]
}

# Publie un message par l'API de RabbitMQ. curl.exe, car PowerShell 5.1 modifie le %2F de l'adresse.
function Publish-Message($exchange, $routingKey, $json) {
    $file = [IO.Path]::GetTempFileName()
    $message = @{ properties = @{ content_type = 'application/json'; delivery_mode = 2 }
                  routing_key = $routingKey; payload = $json; payload_encoding = 'string' } | ConvertTo-Json -Compress
    [IO.File]::WriteAllText($file, $message)
    $answer = curl.exe -s -u ticket:ticket -H 'Content-Type: application/json' --data-binary "@$file" "http://localhost:15672/api/exchanges/%2F/$exchange/publish"
    Remove-Item $file
    Assert-That ($answer -match '"routed":true') "message publie ($routingKey)"
}
