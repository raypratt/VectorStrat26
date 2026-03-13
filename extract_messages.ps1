$lines = Get-Content 'C:\Users\ray.pratt\.claude\projects\C--Users-ray-pratt-AndroidStudioProjects-VectorScout26\3b9afb76-3396-4de0-8ad1-5252501f090d.jsonl'
for($i=2700; $i -lt $lines.Count; $i++) {
    if($lines[$i] -match '"role":"user","content":"') {
        $m = [regex]::Match($lines[$i], '"content":"(.{0,300})')
        if($m.Success) {
            Write-Host "Line $($i+1): $($m.Groups[1].Value)"
        }
    }
}