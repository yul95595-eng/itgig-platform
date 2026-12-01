# =====================================================
# ITGig 智接 · 脚本公共函数（被其余 .ps1 点引入）
# 约束来源：docs/SPEC.md §10
#   1) Windows 中文路径下禁用 `mvn spring-boot:run`（Maven argfile GBK 乱码 → fork 失败）
#   2) 启动后端必须 cwd = backend（H2 文件库相对路径 ./data/itgig 与 ./uploads 才落对位置）
# =====================================================

$ErrorActionPreference = 'Stop'

$Script:Root      = Split-Path -Parent $PSScriptRoot           # itgig-platform/
$Script:Backend   = Join-Path $Root 'backend'
$Script:Frontend  = Join-Path $Root 'frontend'
$Script:Jar       = Join-Path $Backend 'target\itgig-backend.jar'
$Script:Pom       = Join-Path $Backend 'pom.xml'

function Resolve-Maven {
    <# 优先使用仓库内随附的 Maven（IT/apache-maven-3.9.12），退化到 PATH 上的 mvn #>
    $candidates = @(
        (Join-Path (Split-Path -Parent $Root) 'apache-maven-3.9.12\bin\mvn.cmd'),
        (Join-Path (Split-Path -Parent $Root) 'apache-maven\bin\mvn.cmd')
    )
    foreach ($c in $candidates) {
        if (Test-Path $c) { return $c }
    }
    $onPath = Get-Command mvn.cmd -ErrorAction SilentlyContinue
    if ($onPath) { return $onPath.Source }
    $onPath = Get-Command mvn -ErrorAction SilentlyContinue
    if ($onPath) { return $onPath.Source }
    throw '未找到 Maven。请把 apache-maven 解压到 itgig-platform 同级目录，或将 mvn 加入 PATH。'
}

function Invoke-Maven {
    param([string[]]$MvnArgs)
    $mvn = Resolve-Maven
    Write-Host "[mvn] $mvn $($MvnArgs -join ' ')" -ForegroundColor DarkGray
    # -B：batch 模式（SPEC §10 固定用法）；-f 显式指定 POM，无需先 cd
    & $mvn -B -f $Script:Pom @MvnArgs
    if ($LASTEXITCODE -ne 0) { throw "Maven 执行失败，exit=$LASTEXITCODE" }
}

function Require-Jar {
    param([switch]$Force)
    if ($Force -or -not (Test-Path $Script:Jar)) {
        Write-Host '未找到可执行 jar，开始构建（跳过测试以加快首次启动）……' -ForegroundColor Yellow
        Invoke-Maven @('clean', 'package', '-DskipTests')
        Write-Host '构建完成。' -ForegroundColor Green
    }
    if (-not (Test-Path $Script:Jar)) { throw "jar 仍不存在：$Script:Jar" }
}

function Write-Banner {
    param([string]$Text)
    Write-Host ''
    Write-Host ('=' * 64) -ForegroundColor Cyan
    Write-Host " $Text" -ForegroundColor Cyan
    Write-Host ('=' * 64) -ForegroundColor Cyan
}
