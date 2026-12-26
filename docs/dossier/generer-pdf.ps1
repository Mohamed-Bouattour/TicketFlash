# Regenere les schemas UML puis le PDF du dossier (Docker et Chrome necessaires)
$docs = Split-Path $PSScriptRoot -Parent
docker run --rm -v "${docs}\uml:/data" plantuml/plantuml -tsvg -charset UTF-8 '/data/*.puml'
$chrome = 'C:\Program Files\Google\Chrome\Application\chrome.exe'
$profileDir = Join-Path $env:TEMP 'ticketflash-chrome'
$pdf = Join-Path $docs 'Dossier-Partie-A-TicketFlash.pdf'
$page = 'file:///' + (Join-Path $PSScriptRoot 'dossier.html').Replace('\', '/')
Start-Process $chrome -Wait -ArgumentList '--headless=new', '--disable-gpu', "--user-data-dir=`"$profileDir`"", '--no-pdf-header-footer', "--print-to-pdf=`"$pdf`"", $page
Get-Item $pdf | Select-Object Name, Length
