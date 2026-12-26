# Bonus : 100 clients veulent la meme place, puis un robot insiste.
. "$PSScriptRoot\common.ps1"

# Envoie toutes les requetes en parallele avec curl et renvoie les codes HTTP
function Send-Parallel($requests) {
    $file = [IO.Path]::GetTempFileName()
    [IO.File]::WriteAllText($file, ($requests -join "next`n"))
    curl.exe -s -Z --parallel-immediate --parallel-max 100 -K $file
    Remove-Item $file
}

$show = New-Show 'Concert foule' 1
$seat = $show.Seats[0].id

Write-Step '100 reservations simultanees de la meme place, par 100 clients differents'
$requests = foreach ($i in 1..100) {
    "url = `"$Gateway/api/bookings`"`nheader = `"Authorization: Bearer $(New-Token "foule$i")`"`nheader = `"Idempotency-Key: $([Guid]::NewGuid())`"`n" +
    "header = `"Content-Type: application/json`"`ndata = `"{\`"seatId\`":$seat}`"`noutput = `"NUL`"`nwrite-out = `"%{http_code}\n`"`n"
}
$codes = Send-Parallel $requests
$codes | Group-Object | ForEach-Object { Write-Info "code $($_.Name) : $($_.Count) fois" }
Assert-That (@($codes | Where-Object { $_ -eq '201' }).Count -eq 1) 'une seule reservation reussit'
Assert-That (@($codes | Where-Object { $_ -eq '409' }).Count -eq 99) 'les 99 autres recoivent 409'
Assert-That ((Invoke-Sql booking "SELECT COUNT(*) FROM booking WHERE seat_id = $seat") -eq 1) 'une seule reservation en base'

Write-Step 'Un robot envoie 100 requetes d un coup avec le meme compte'
$token = New-Token "robot$(Get-Random)"
$requests = foreach ($i in 1..100) {
    "url = `"$Gateway/api/bookings/1`"`nheader = `"Authorization: Bearer $token`"`noutput = `"NUL`"`nwrite-out = `"%{http_code}\n`"`n"
}
$codes = Send-Parallel $requests
$codes | Group-Object | ForEach-Object { Write-Info "code $($_.Name) : $($_.Count) fois" }
Assert-That (@($codes | Where-Object { $_ -eq '429' }).Count -gt 50) 'la plupart des requetes sont bloquees (429)'
Assert-That ((Invoke-Api GET '/api/shows').Code -eq 200) 'les autres clients ne sont pas genes'
Write-Host "`nBonus reussi" -ForegroundColor Green
