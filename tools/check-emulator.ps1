param([Parameter(Mandatory)][ValidatePattern('^emulator-[0-9]+$')][string]$Serial)
$ErrorActionPreference='Stop'
function Invoke-TestAdb {
    $output=& adb -s $Serial @args
    if ($LASTEXITCODE -ne 0) { throw "adb failed $Serial" }
    return ($output -join ' ')
}
function Get-ActionCount([string]$Key) {
    $prefs=[xml](Invoke-TestAdb shell run-as io.github.tritejia.skipad.debug cat shared_prefs/skip.xml)
    return [int]$prefs.SelectSingleNode("//int[@name='count_$Key']/@value").Value
}
function Test-Example([string]$Mode,[string]$Label,[string]$Key,[int]$Expected,[string]$Result) {
    $before=Get-ActionCount $Key
    $null=Invoke-TestAdb shell am start -W -f 0x10008000 -n local.skip.fixture/.Sample --es mode $Mode --es label $Label
    if ($Mode -eq 'motion') {
        Start-Sleep -Milliseconds 600
        $null=Invoke-TestAdb emu sensor set acceleration '20:9:0'
        Start-Sleep -Milliseconds 180
        $null=Invoke-TestAdb emu sensor set acceleration '0:9.78:0.81'
    }
    Start-Sleep -Milliseconds 1600
    $delta=(Get-ActionCount $Key)-$before
    $focused=Invoke-TestAdb shell 'dumpsys window | grep mCurrentFocus'
    if ($focused -notmatch 'local.skip.(fixture|shop)/') { throw 'Unexpected foreground app' }
    $ui=Invoke-TestAdb exec-out uiautomator dump /dev/tty
    if ($delta -ne $Expected -or !$ui.Contains('text="'+$Result+'"')) {
        throw "$Serial $Mode $Label expected $Expected and $Result / actual $delta $focused"
    }
    Write-Output "$Serial PASS $Mode $Label -> $Result delta=$delta"
    Start-Sleep -Milliseconds 1400
}
Test-Example popup '关闭广告' popup 1 DISMISSED
Test-Example popup '关闭' popup 0 '关闭'
Test-Example motion '摇一摇查看详情' guard 1 RETURNED
Test-Example motion '普通页面' guard 0 DESTINATION
