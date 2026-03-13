$transformsDir = 'C:\Users\ray.pratt\.gradle\caches\8.13\transforms'
Get-ChildItem -Path $transformsDir -Directory | Where-Object { $_.Name -match '-[0-9a-f]{8}-[0-9a-f]{4}-' } | ForEach-Object {
    $tempDir = $_.FullName
    $hash = $_.Name -replace '-[0-9a-f]{8}-[0-9a-f]{4}.*$', ''
    $immutable = Join-Path $transformsDir $hash
    if (-not (Test-Path $immutable)) {
        Move-Item -Path $tempDir -Destination $immutable -Force
        Write-Host "Moved $($_.Name)"
    } else {
        Remove-Item -Path $tempDir -Recurse -Force
        Write-Host "Removed dup $($_.Name)"
    }
}
Write-Host 'Done'
