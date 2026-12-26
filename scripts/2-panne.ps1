# Scenario 2 : panne du consommateur. Les messages attendent dans RabbitMQ.
. "$PSScriptRoot\common.ps1"

$show = New-Show 'Concert panne'
try {
    Write-Step 'On arrete payment-service'
    Invoke-Compose stop payment-service

    Write-Step 'Cinq clients reservent quand meme'
    $bookings = foreach ($i in 0..4) {
        $answer = Invoke-Api POST '/api/bookings' "client$i" @{ seatId = $show.Seats[$i].id }
        Assert-That ($answer.Code -eq 201) "client$i a reserve la place $($show.Seats[$i].label)"
        [pscustomobject]@{ Id = $answer.Body.id; User = "client$i" }
    }
    Wait-Until { (Get-QueueSize 'payment.seat-reserved') -eq 5 } '5 messages en attente dans payment.seat-reserved'
    Write-Info 'A montrer aussi : http://localhost:15672 (ticket / ticket), onglet Queues'
    Assert-That ((Invoke-Api GET '/api/shows').Code -eq 200) 'le catalogue reste consultable'
    $down = Invoke-Api POST '/api/payments' 'client0' @{ bookingId = $bookings[0].Id }
    Assert-That ($down.Code -eq 503) '503 clair pour un paiement'
} finally {
    Write-Step 'On redemarre payment-service'
    Invoke-Compose up -d --wait --no-build payment-service
}
Wait-Until { (Get-QueueSize 'payment.seat-reserved') -eq 0 } 'la queue est vide : les messages sont traites'
foreach ($b in $bookings) {
    Wait-Until { (Invoke-Api GET "/api/payments/$($b.Id)" $b.User).Body.status -eq 'AWAITING_CLIENT' } "payment connait la reservation $($b.Id)"
}
Write-Step 'client0 peut maintenant payer'
$paid = Invoke-Api POST '/api/payments' 'client0' @{ bookingId = $bookings[0].Id }
Assert-That ($paid.Code -eq 202) '202 : paiement accepte'
Wait-Until { (Get-SeatStatus $show.Id $show.Seats[0].id) -eq 'SOLD' } 'place SOLD'
Write-Host "`nScenario 2 reussi" -ForegroundColor Green
