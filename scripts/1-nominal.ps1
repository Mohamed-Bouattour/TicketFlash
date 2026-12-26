# Scenario 1 : flux nominal. Reserver, payer, place SOLD, catalogue mis a jour.
. "$PSScriptRoot\common.ps1"

Write-Step 'L organisateur cree un spectacle'
$show = New-Show 'Concert nominal'
$seat = $show.Seats[0].id

Write-Step "Alice reserve la place $($show.Seats[0].label)"
$booking = Invoke-Api POST '/api/bookings' 'alice' @{ seatId = $seat }
Assert-That ($booking.Code -eq 201) "201, reservation $($booking.Body.id), $($booking.Body.amount) EUR, expire a $($booking.Body.expiresAt)"
Wait-Until { (Get-SeatStatus $show.Id $seat) -eq 'HELD' } 'catalogue : place HELD'

Write-Step 'Bob veut la meme place'
$refused = Invoke-Api POST '/api/bookings' 'bob' @{ seatId = $seat }
Assert-That ($refused.Code -eq 409) "409 : $($refused.Body.detail)"

Write-Step 'Alice paie'
Wait-Until { $script:payment = Invoke-Api POST '/api/payments' 'alice' @{ bookingId = $booking.Body.id }; $payment.Code -eq 202 } '202 : paiement accepte, traitement en arriere-plan'
Wait-Until { (Invoke-Api GET "/api/bookings/$($booking.Body.id)" 'alice').Body.status -eq 'CONFIRMED' } 'reservation CONFIRMED'
Wait-Until { (Get-SeatStatus $show.Id $seat) -eq 'SOLD' } 'catalogue : place SOLD'

Write-Step 'Trace de l achat'
(Invoke-Api GET "/api/bookings/$($booking.Body.id)" 'alice').Body.history | ForEach-Object { Write-Info "booking  $($_.at)  $($_.userId)  $($_.action)" }
(Invoke-Api GET "/api/payments/$($booking.Body.id)" 'alice').Body.history | ForEach-Object { Write-Info "payment  $($_.at)  $($_.userId)  $($_.action)" }
Write-Host "`nScenario 1 reussi" -ForegroundColor Green
