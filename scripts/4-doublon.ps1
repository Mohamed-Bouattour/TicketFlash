# Scenario 4 : doublon. Le meme PaymentCompleted (meme eventId) est rejoue : un seul effet.
. "$PSScriptRoot\common.ps1"

$show = New-Show 'Concert doublon'
$seat = $show.Seats[0].id

Write-Step 'Un achat normal'
$id = (Invoke-Api POST '/api/bookings' 'alice' @{ seatId = $seat }).Body.id
Wait-Until { (Invoke-Api POST '/api/payments' 'alice' @{ bookingId = $id }).Code -eq 202 } 'paiement accepte'
Wait-Until { (Invoke-Api GET "/api/bookings/$id" 'alice').Body.status -eq 'CONFIRMED' } 'place vendue'
$versionBefore = Invoke-Sql booking "SELECT seat_version FROM seat WHERE id = $seat"

Write-Step 'On rejoue exactement le meme message'
$json = Invoke-Sql payment "SELECT body FROM outbox_event WHERE routing_key = 'payment.completed' AND JSON_EXTRACT(body, '$.payload.bookingId') = $id"
$eventId = ($json | ConvertFrom-Json).eventId
Write-Info "eventId $eventId"
Publish-Message 'ticket.events' 'payment.completed' $json
Start-Sleep 2
Wait-Until { (Get-QueueSize 'booking.payment-completed') -eq 0 } 'booking a lu le doublon'

Write-Step 'Un seul effet'
$history = (Invoke-Api GET "/api/bookings/$id" 'alice').Body.history
Assert-That (@($history | Where-Object action -eq 'SEAT_SOLD').Count -eq 1 -and $history.Count -eq 2) 'journal : une seule vente, aucune autre action'
Assert-That ((Invoke-Sql booking "SELECT seat_version FROM seat WHERE id = $seat") -eq $versionBefore) "version de la place inchangee ($versionBefore)"
Assert-That ((Invoke-Sql booking "SELECT COUNT(*) FROM processed_event WHERE event_id = '$eventId'") -eq 1) 'processed_event : une seule ligne pour cet eventId'
Assert-That ((Get-QueueSize 'booking.payment-completed.dlq') -eq 0) 'aucune erreur : la dead-letter queue est vide'
Write-Host "`nScenario 4 reussi" -ForegroundColor Green
