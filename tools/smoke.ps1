# PowerShell 7. Use with an unlocked test phone, from the running SkipAd dashboard.
param(
    [Parameter(Mandatory)][string]$Serial,
    [string[]]$Packages = @('com.baidu.tieba','com.baidu.netdisk','com.baidu.BaiduMap',
        'tv.danmaku.bili','com.zhihu.android','com.xingin.xhs','com.sankuai.meituan',
        'com.autonavi.minimap','com.ss.android.ugc.aweme'),
    [switch]$InventoryOnly
)
$ErrorActionPreference = 'Stop'
$before = $null
$client = 'io.github.tritejia.skipad'
function Invoke-PhoneShell([string]$Command) {
    $result = & adb -s $Serial shell $Command
    if ($LASTEXITCODE -ne 0) { throw "Device command failed" }
    return ($result -join " ").Trim()
}
function Read-Dashboard {
    $focused = Invoke-PhoneShell 'dumpsys window | grep mCurrentFocus'
    if (!$focused.Contains("$client/")) { throw '请打开轻跳首页，确认手机已解锁。' }
    # Query only SkipAd. UI Automator can temporarily interrupt other accessibility
    # clients, so never run a hierarchy dump while the target app is in foreground.
    $raw = (& adb -s $Serial exec-out uiautomator dump /dev/tty) -join ''
    if ($raw -notmatch '(?s)<hierarchy.*?</hierarchy>') { return }
    $root = [xml]$Matches[0]
    $labels = @($root.SelectNodes("//node[@package='$client' and @text!='']") | ForEach-Object { $_.GetAttribute('text') })
    $numbers = @($labels | Where-Object { $_ -match '^\d+$' })
    if ($labels -contains '自动跳过中' -and $numbers.Count -eq 3) { return $numbers }
}
function Get-Counters {
    foreach ($attempt in 1..3) {
        $numbers = Read-Dashboard
        Start-Sleep -Milliseconds 1200
        if ($numbers -and (Invoke-PhoneShell "dumpsys accessibility | grep 'Bound services:' | grep -F '轻跳' || true")) {
            return $numbers
        }
        $null = Invoke-PhoneShell "am start -W -f 0x34000000 -n $client/.MainActivity"
        Start-Sleep -Milliseconds 700
    }
    throw '请确认已完成引导、服务已连接且首页显示自动跳过中。'
}
foreach ($pkg in $Packages) {
    if ($pkg -notmatch '^[a-zA-Z][a-zA-Z0-9_.]+$') { throw 'Invalid package' }
    $version = (Invoke-PhoneShell "dumpsys package $pkg | grep versionName | head -1") -replace 'versionName=',''
    $component = Invoke-PhoneShell "cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER $pkg | tail -1"
    if (!$component.StartsWith("$pkg/") -or $component -notmatch '^[A-Za-z0-9_./$]+$') {
        Write-Warning "$pkg unavailable"
        continue
    }
    if ($InventoryOnly) { [pscustomobject]@{App=$pkg;Version=$version;Launcher=$component}; continue }
    if (!$before) { $before = Get-Counters }
    $cold = !(Invoke-PhoneShell "pidof $pkg || true")
    $null = Invoke-PhoneShell "am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -f 0x10200000 -n '$component'"
    $ids = @()
    $activities = @()
    $seen = $false
    $clock = [Diagnostics.Stopwatch]::StartNew()
    while ($clock.Elapsed.TotalSeconds -lt 7) {
        Start-Sleep -Milliseconds 180
        $focus = Invoke-PhoneShell 'dumpsys window | grep mCurrentFocus'
        if ($focus.Contains("$pkg/")) {
            $seen = $true
            # Only return potential ad control resource names, never screen text.
            if ($focus -match '/([a-zA-Z0-9_.$]+)') {
                $activity = $Matches[1].Split('.')[-1]
                if (!$activities.Count -or !$activities[-1].StartsWith("$activity@")) {
                    $activities += "$activity@$($clock.ElapsedMilliseconds)ms"
                }
            }
            $match = Invoke-PhoneShell "dumpsys activity $pkg | grep -iEo '[a-zA-Z0-9_.]+:id/[a-zA-Z0-9_]*(skip|ad_close|close_ad)[a-zA-Z0-9_]*' | sort -u | head -8"
            if ($match) { $ids += $match }
        }
    }
    if (!$seen -or !$focus.Contains("$pkg/")) { throw "$pkg 未保持前台，请检查授权弹窗或手动切换。" }
    $null = Invoke-PhoneShell "am start -W -f 0x34000000 -n $client/.MainActivity"
    Start-Sleep -Milliseconds 700
    $after = Get-Counters
    [pscustomobject]@{
        App=$pkg; Version=$version; ProcessAbsentAtStart=$cold
        Splash=[int]$after[0]-[int]$before[0]; Popup=[int]$after[1]-[int]$before[1]
        Back=[int]$after[2]-[int]$before[2]; CandidateIds=(($ids | Sort-Object -Unique) -join ' ')
        Activities=($activities -join ' ')
    }
    $before = $after
}
