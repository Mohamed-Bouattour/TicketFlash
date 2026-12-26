# Scenario 3 : message en echec. Montant negatif : 3 tentatives, puis dead-letter queue.
. "$PSScriptRoot\common.ps1"

$dlq = 'payment.seat-reserved.dlq'
$before = Get-QueueSize $dlq
Write-Step "Avant : $before message(s) dans $dlq"

Write-Step 'On envoie a payment un SeatReserved avec un montant de -5 EUR'
$eventId = [Guid]::NewGuid().ToString()
$json = '{"eventId":"' + $eventId + '","type":"SeatReserved","version":1,"occurredAt":"2026-01-01T10:00:00Z",' +
        '"payload":{"bookingId":999999999,"showId":1,"seatId":1,"seatVersion":1,"userId":"pirate","amount":-5.00,"expiresAt":"2030-01-01T10:00:00Z"}}'
# amq.default : le message va seulement dans la queue de payment
Publish-Message 'amq.default' 'payment.seat-reserved' $json

Wait-Until { (Get-QueueSize $dlq) -eq ($before + 1) } "le message est dans $dlq" 30
Assert-That ((Get-QueueSize 'payment.seat-reserved') -eq 0) 'la queue normale n est pas bloquee'
Assert-That ((Invoke-Sql payment 'SELECT COUNT(*) FROM payment WHERE booking_id = 999999999') -eq 0) 'aucun paiement cree'

Write-Step 'Journal de payment-service'
Invoke-Compose logs --since 30s --no-log-prefix payment-service | Select-String 'Retries exhausted|Montant invalide' | Select-Object -First 2 | ForEach-Object { Write-Info $_.Line.Trim() }
Write-Host "`nScenario 3 reussi" -ForegroundColor Green
