param([string]$Wrangler="")
$ErrorActionPreference="Stop"
$env:WRANGLER_SEND_METRICS="false"
$env:NODE_USE_SYSTEM_CA="1"
$env:WRANGLER_HIDE_BANNER="true"
$homeDir=Join-Path $env:LOCALAPPDATA 'KrishnaAtelier\Relay52'
New-Item -ItemType Directory -Force $homeDir | Out-Null
if(!$Wrangler){
    npm.cmd install --prefix $homeDir --no-fund --no-audit wrangler@4.177.0
    if($LASTEXITCODE){throw 'Install Node.js 24 with npm and try again'}
    $Wrangler=Join-Path $homeDir 'node_modules\.bin\wrangler.cmd'
}
$secret=Join-Path $homeDir 'access.json'
if(!(Test-Path $secret)){
    $bytes=New-Object byte[] 16
    $rng=[Security.Cryptography.RandomNumberGenerator]::Create()
    $rng.GetBytes($bytes)
    $rng.Dispose()
    $token=[BitConverter]::ToString($bytes).Replace('-','').ToLowerInvariant()
    @{ACCESS=$token}|ConvertTo-Json -Compress|Set-Content $secret -Encoding ascii
}
$token=(Get-Content $secret -Raw|ConvertFrom-Json).ACCESS
Copy-Item "$PSScriptRoot\worker.mjs" $homeDir -Force
$config=Join-Path $homeDir 'wrangler.jsonc'
if(!(Test-Path $config)){
    (Get-Content "$PSScriptRoot\wrangler.jsonc" -Raw).Replace('atelier-mirror-52',('atelier-52-'+[guid]::NewGuid().ToString('N').Substring(0,10))) | Set-Content $config -Encoding ascii
}
Push-Location $homeDir
try{
    $login=& $Wrangler whoami 2>&1 | Out-String
    if($login -match 'not authenticated|not logged in'){& $Wrangler login}
    $result=& $Wrangler deploy --secrets-file $secret 2>&1 | Tee-Object -FilePath deploy.log | Out-String
    if($LASTEXITCODE -or $result -notmatch 'https://[a-z0-9.-]+\.workers\.dev'){
        throw "Deployment incomplete. See $homeDir\deploy.log"
    }
    $url=$Matches[0]
    [IO.File]::WriteAllText((Join-Path $homeDir 'Private-relay-link.txt'),"$url#$token")
    Write-Host "Keep $homeDir\Private-relay-link.txt private. Paste its full contents into both phones."
}finally{Pop-Location}
