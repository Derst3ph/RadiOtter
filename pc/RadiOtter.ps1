# Starts the RadiOtter PC app in Chrome (or Edge) and runs a small helper next to it.
# A web page may not read the song title of most radio streams, so the helper does it.
# It only listens on this computer, answers only the window it has started (random key)
# and ends a few minutes after the app is closed.
param([switch]$NoBrowser)

$ErrorActionPreference = 'Stop'

$token = [guid]::NewGuid().ToString('N')
$listener = New-Object Net.Sockets.TcpListener ([Net.IPAddress]::Loopback), 0
$listener.Start()
$port = $listener.LocalEndpoint.Port

function Read-Exactly($stream, [int]$count) {
    $buffer = New-Object byte[] $count
    $done = 0
    while ($done -lt $count) {
        $n = $stream.Read($buffer, $done, $count - $done)
        if ($n -le 0) { throw 'stream ended' }
        $done += $n
    }
    return , $buffer
}

# Many radio servers answer with "ICY 200 OK", which .NET's web classes reject,
# so the stream is requested over a plain connection.
function Open-Stream([string]$url) {
    $cookies = @{}
    foreach ($hop in 1..6) {
        $uri = [uri]$url
        if ($uri.Scheme -notin 'http', 'https') { throw 'not a web address' }
        $tcp = New-Object Net.Sockets.TcpClient
        $keep = $false
        try {
            if (-not $tcp.ConnectAsync($uri.DnsSafeHost, $uri.Port).Wait(5000)) { throw 'no connection' }
            $tcp.ReceiveTimeout = 6000
            $tcp.SendTimeout = 6000
            $stream = $tcp.GetStream()
            if ($uri.Scheme -eq 'https') {
                $stream = New-Object Net.Security.SslStream $stream
                $stream.AuthenticateAsClient($uri.DnsSafeHost, $null, [Security.Authentication.SslProtocols]::Tls12, $false)
            }
            $cookie = ($cookies.GetEnumerator() | ForEach-Object { "$($_.Key)=$($_.Value)" }) -join '; '
            $ask = "GET $($uri.PathAndQuery) HTTP/1.0`r`nHost: $($uri.Authority)`r`nUser-Agent: RadiOtter`r`nIcy-MetaData: 1`r`n"
            if ($cookie) { $ask += "Cookie: $cookie`r`n" }
            $bytes = [Text.Encoding]::ASCII.GetBytes("$ask`r`n")
            $stream.Write($bytes, 0, $bytes.Length)

            $head = New-Object Text.StringBuilder
            while (-not $head.ToString().EndsWith("`r`n`r`n")) {
                $byte = $stream.ReadByte()
                if ($byte -lt 0 -or $head.Length -gt 32KB) { throw 'no answer' }
                [void]$head.Append([char]$byte)
            }
            $lines = $head.ToString() -split "`r`n"
            $status = ($lines[0] -split ' ')[1]
            $headers = @{}
            foreach ($line in $lines) {
                if ($line -match '^([^:]+):\s*(.*)$') {
                    $name = $Matches[1]; $value = $Matches[2]
                    if ($name -eq 'Set-Cookie' -and $value -match '^([^=;]+)=([^;]*)') { $cookies[$Matches[1]] = $Matches[2] }
                    else { $headers[$name] = $value }
                }
            }
            if ($status -match '^30[12378]$' -and $headers['Location']) {
                $url = (New-Object Uri $uri, $headers['Location']).AbsoluteUri
                continue
            }
            if ($status -ne '200') { throw "status $status" }
            $keep = $true
            return @{ Client = $tcp; Stream = $stream; Headers = $headers }
        } finally {
            if (-not $keep) { $tcp.Close() }
        }
    }
    throw 'too many redirects'
}

# Radio streams carry the title between the audio data ("ICY metadata"). Many send their own
# name first and the song only later, so a second connection reads along with the station
# that is playing. It runs in the background and writes the latest title into $now.
$reader = {
    param($now)
    while ($true) {
        $url = $now.url
        if (-not $url -or ((Get-Date) - $now.asked).TotalSeconds -gt 45) { Start-Sleep -Milliseconds 300; continue }
        $source = $null
        try {
            $source = Open-Stream $url
            $interval = 0
            [void][int]::TryParse($source.Headers['icy-metaint'], [ref]$interval)
            if ($interval -le 0 -or $interval -gt 1MB) { throw 'no titles' }
            while ($now.url -eq $url -and ((Get-Date) - $now.asked).TotalSeconds -le 45) {
                [void](Read-Exactly $source.Stream $interval)
                $length = (Read-Exactly $source.Stream 1)[0] * 16
                if (-not $length) { continue }
                $bytes = Read-Exactly $source.Stream $length
                try { $text = (New-Object Text.UTF8Encoding $false, $true).GetString($bytes) }
                catch { $text = [Text.Encoding]::GetEncoding(28591).GetString($bytes) }
                if ($text -match "StreamTitle='(.*?)';" -and $now.url -eq $url) {
                    $title = $Matches[1].Trim()
                    # Placeholders such as "***" are not a title.
                    $now.title = if ($title -match '[\p{L}\p{N}]') { $title } else { '' }
                }
            }
        } catch {
            # Try again later, unless the station has changed in the meantime.
            foreach ($wait in 1..30) { if ($now.url -ne $url) { break }; Start-Sleep -Milliseconds 500 }
        } finally {
            if ($source) { $source.Client.Close() }
        }
    }
}

$now = [hashtable]::Synchronized(@{ url = ''; title = ''; asked = Get-Date })
$functions = (${function:Read-Exactly}, ${function:Open-Stream} | ForEach-Object { $_.Ast.Extent.Text }) -join "`n"
$background = [powershell]::Create()
[void]$background.AddScript($functions).AddStatement().AddScript($reader.ToString()).AddArgument($now)
[void]$background.BeginInvoke()

function Send-Answer($client, [string]$status, [string]$body) {
    $bytes = [Text.Encoding]::UTF8.GetBytes($body)
    $head = "HTTP/1.1 $status`r`nAccess-Control-Allow-Origin: *`r`nAccess-Control-Allow-Private-Network: true`r`n" +
        "Content-Type: application/json; charset=utf-8`r`nContent-Length: $($bytes.Length)`r`nConnection: close`r`n`r`n"
    $out = $client.GetStream()
    $headBytes = [Text.Encoding]::ASCII.GetBytes($head)
    $out.Write($headBytes, 0, $headBytes.Length)
    $out.Write($bytes, 0, $bytes.Length)
}

# The mini player: the app window itself, small, in the corner and on top of everything.
$script:pinned = [IntPtr]::Zero
function Set-MiniWindow([string]$mode) {
    if (-not ('RadiOtterWindow' -as [type])) {
        Add-Type -AssemblyName System.Windows.Forms
        Add-Type @'
using System;
using System.Text;
using System.Runtime.InteropServices;
public static class RadiOtterWindow {
    delegate bool Callback(IntPtr window, IntPtr unused);
    [DllImport("user32.dll")] static extern bool EnumWindows(Callback callback, IntPtr unused);
    [DllImport("user32.dll", CharSet = CharSet.Unicode)] static extern int GetWindowText(IntPtr window, StringBuilder text, int max);
    [DllImport("user32.dll")] public static extern bool IsZoomed(IntPtr window);
    [DllImport("user32.dll")] public static extern bool ShowWindow(IntPtr window, int command);
    [DllImport("user32.dll")] public static extern bool SetWindowPos(IntPtr window, IntPtr after, int x, int y, int width, int height, uint flags);
    public static IntPtr Find(string title) {
        IntPtr found = IntPtr.Zero;
        EnumWindows((window, unused) => {
            var text = new StringBuilder(256);
            GetWindowText(window, text, text.Capacity);
            if (text.ToString() != title) return true;
            found = window;
            return false;
        }, IntPtr.Zero);
        return found;
    }
}
'@
    }
    $onTop = [IntPtr](-1)
    $normal = [IntPtr](-2)
    if ($mode -eq 'on') {
        $window = [RadiOtterWindow]::Find("RadiOtter $port")
        if ($window -eq [IntPtr]::Zero) { return }
        if ([RadiOtterWindow]::IsZoomed($window)) { [void][RadiOtterWindow]::ShowWindow($window, 9) }
        $script:pinned = $window
        $area = [Windows.Forms.Screen]::FromHandle($window).WorkingArea
        [void][RadiOtterWindow]::SetWindowPos($window, $onTop, $area.Right - 360, $area.Bottom - 250, 360, 250, 0x40)
    } elseif ($script:pinned -ne [IntPtr]::Zero) {
        if ($mode -eq 'off') {
            # First a size that fits the screen (used when un-maximised), then maximise.
            $area = [Windows.Forms.Screen]::FromHandle($script:pinned).WorkingArea
            $width = [Math]::Min(1200, $area.Width)
            $height = [Math]::Min(780, $area.Height)
            [void][RadiOtterWindow]::SetWindowPos($script:pinned, $normal, $area.Left + [int](($area.Width - $width) / 2),
                $area.Top + [int](($area.Height - $height) / 2), $width, $height, 0x40)
            [void][RadiOtterWindow]::ShowWindow($script:pinned, 3)
        } else {
            [void][RadiOtterWindow]::SetWindowPos($script:pinned, $normal, 0, 0, 0, 0, 0x3)
        }
        $script:pinned = [IntPtr]::Zero
    }
}

if ($NoBrowser) {
    Write-Output "$port.$token"
} else {
    # The normal browser profile, so that the favourites are the ones already saved there.
    $browser = @(
        foreach ($name in 'chrome.exe', 'msedge.exe') {
            foreach ($hive in 'HKCU:', 'HKLM:') {
                (Get-ItemProperty "$hive\SOFTWARE\Microsoft\Windows\CurrentVersion\App Paths\$name" -ErrorAction SilentlyContinue).'(default)'
            }
        }
    ) | Where-Object { $_ -and (Test-Path $_) } | Select-Object -First 1
    if (-not $browser) { throw 'Neither Chrome nor Edge was found.' }
    $page = ([uri](Join-Path $PSScriptRoot 'index.html')).AbsoluteUri + "#helper=$port.$token"
    Start-Process $browser "--app=$page --window-size=1200,780"
}

# The open page asks every few seconds (about once a minute when minimised).
$seen = $tick = Get-Date
while ($true) {
    if (-not $listener.Pending()) {
        Start-Sleep -Milliseconds 200
        # After standby the page needs a moment to ask again.
        if (((Get-Date) - $tick).TotalSeconds -gt 30) { $seen = Get-Date }
        $tick = Get-Date
        if (((Get-Date) - $seen).TotalMinutes -gt 5) { break }
        continue
    }
    $client = $listener.AcceptTcpClient()
    try {
        $client.ReceiveTimeout = 2000
        $reader = New-Object IO.StreamReader $client.GetStream()
        $first = $reader.ReadLine()
        while ($reader.ReadLine()) { }
        if ($first -match "^GET /window\?k=$token&mode=(on|off|unpin) ") {
            $seen = $tick = Get-Date
            try { Set-MiniWindow $Matches[1] } catch { }
            Send-Answer $client '200 OK' '{}'
            continue
        }
        if ($first -notmatch "^(GET|OPTIONS) /title\?k=$token&url=([^ &]*) ") {
            Send-Answer $client '403 Forbidden' '{}'
            continue
        }
        $seen = $tick = Get-Date
        $url = [uri]::UnescapeDataString($Matches[2])
        $title = ''
        if ($Matches[1] -eq 'GET' -and $url -match '^https?://') {
            if ($now.url -ne $url) { $now.title = ''; $now.url = $url }
            $now.asked = Get-Date
            $title = $now.title
        }
        Send-Answer $client '200 OK' (ConvertTo-Json @{ title = [string]$title } -Compress)
    } catch {
        # A broken request must not end the helper.
    } finally {
        $client.Close()
    }
}
$listener.Stop()
$now.url = ''
