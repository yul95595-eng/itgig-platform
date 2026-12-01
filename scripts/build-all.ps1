<#
build-all.ps1 —— 全量构建：后端测试 + 打包，前端类型检查 + 打包
用法：
    .\scripts\build-all.ps1                 # 后端 clean package（含 58 例测试）+ 前端 typecheck + build
    .\scripts\build-all.ps1 -SkipTests      # 跳过后端测试（仅应急，正式交付必须跑测试）
    .\scripts\build-all.ps1 -SkipFrontend   # 只构建后端
说明：
    按 SPEC §10，Maven 一律以 `-B -f backend\pom.xml` 调用，**不使用** spring-boot:run。
    期望测试结果：Tests run: 58, Failures: 0, Errors: 0, Skipped: 0（详见 docs/05-测试报告.md）。
#>
param(
    [switch]$SkipTests,
    [switch]$SkipFrontend
)

. (Join-Path $PSScriptRoot 'common.ps1')

Write-Banner 'ITGig 全量构建'

# ---------- 1. 后端 ----------
$mvnArgs = @('clean', 'package')
if ($SkipTests) { $mvnArgs += '-DskipTests' }
Invoke-Maven -MvnArgs $mvnArgs

if (-not (Test-Path $Script:Jar)) { throw "后端 jar 未生成：$Script:Jar" }
Write-Host "[ok] 后端产物：$Script:Jar" -ForegroundColor Green

if (-not $SkipTests) {
    $report = Join-Path $Backend 'target\surefire-reports\com.itgig.service.SettlementServiceTest.txt'
    if (Test-Path $report) {
        Write-Host '---- surefire 抽样（SettlementServiceTest）----' -ForegroundColor DarkGray
        Get-Content $report -TotalCount 4 | ForEach-Object { Write-Host $_ }
    }
    $total = 0
    $fail = 0
    Get-ChildItem (Join-Path $Backend 'target\surefire-reports') -Filter '*.txt' -ErrorAction SilentlyContinue | ForEach-Object {
        $line = Select-String -Path $_.FullName -Pattern 'Tests run:.*' | Select-Object -First 1
        if ($line -match 'Tests run:\s*(\d+).*Failures:\s*(\d+).*Errors:\s*(\d+)') {
            $total += [int]$Matches[1]
            $fail += [int]$Matches[2] + [int]$Matches[3]
        }
    }
    Write-Host "[test] 用例合计 $total，失败/错误 $fail" -ForegroundColor ($(if ($fail -eq 0) { 'Green' } else { 'Red' }))
    if ($total -ne 58 -or $fail -ne 0) {
        Write-Host '[warn] 与 docs/05 记录的「58 例全绿」不一致，请核对。' -ForegroundColor Yellow
    }
}

# ---------- 2. 前端 ----------
if (-not $SkipFrontend) {
    if (-not (Get-Command npm -ErrorAction SilentlyContinue)) {
        throw '未找到 npm。请安装 Node.js 18+ 后重试。'
    }
    Push-Location $Frontend
    try {
        if (-not (Test-Path 'node_modules')) {
            Write-Host '[npm] 安装依赖……' -ForegroundColor Yellow
            & npm install
            if ($LASTEXITCODE -ne 0) { throw "npm install 失败，exit=$LASTEXITCODE" }
        }
        Write-Host '[npm] vue-tsc 类型检查……' -ForegroundColor Cyan
        & npm run typecheck
        if ($LASTEXITCODE -ne 0) { throw "npm run typecheck 失败，exit=$LASTEXITCODE" }

        Write-Host '[npm] vite build……' -ForegroundColor Cyan
        & npm run build
        if ($LASTEXITCODE -ne 0) { throw "npm run build 失败，exit=$LASTEXITCODE" }
    }
    finally { Pop-Location }
    Write-Host '[ok] 前端产物：frontend\dist' -ForegroundColor Green
}

Write-Banner '构建完成'
Write-Host '  启动后端： .\scripts\start-backend.ps1'
Write-Host '  启动前端： .\scripts\start-frontend.ps1'
Write-Host '  交付验收： 见 docs/06-部署运行手册.md 与 docs/05-测试报告.md'
