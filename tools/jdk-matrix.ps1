# T0 on Java 17, 21 and 25 (Windows). See tools/jdk-matrix.sh.
#   powershell -File tools\jdk-matrix.ps1            # 17 21 25
#   powershell -File tools\jdk-matrix.ps1 21 25
param([int[]]$Versions = @(17, 21, 25))
$root = Split-Path -Parent $PSScriptRoot
$summary = @()
$fail = 0
foreach ($v in $Versions) {
    Write-Host "=== T0 on JDK $v"
    & "$root\gradlew.bat" --no-daemon -p $root cleanTest test "-PtestJdk=$v" -x javadoc
    if ($LASTEXITCODE -eq 0) {
        $t = 0; $s = 0; $f = 0
        Get-ChildItem "$root\build\test-results\test\*.xml" | ForEach-Object {
            $x = [xml](Get-Content $_.FullName -Encoding UTF8)
            $t += [int]$x.testsuite.tests; $s += [int]$x.testsuite.skipped
            $f += [int]$x.testsuite.failures + [int]$x.testsuite.errors
        }
        $summary += "JDK ${v}: PASS ($t tests, $s skipped, $f failed)"
    } else {
        $summary += "JDK ${v}: FAIL"
        $fail = 1
    }
}
$summary | ForEach-Object { Write-Host $_ }
exit $fail
