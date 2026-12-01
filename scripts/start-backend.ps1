<#
.start-backend.ps1 —— 一键启动后端（默认 H2 文件库 + 幂等种子数据）
用法：
    .\scripts\start-backend.ps1                 # 默认库，首次自动构建
    .\scripts\start-backend.ps1 -Rebuild        # 强制重新打包后再启动
    .\scripts\start-backend.ps1 -Profile mysql  # 切换 MySQL 8（需先建库并改 application-mysql.yml）
    .\scripts\start-backend.ps1 -Reset          # 先删除 backend\data 与 backend\uploads，回到纯净种子态
说明：
    按 SPEC §10，Windows 中文路径下**禁止** `mvn spring-boot:run`，一律 `java -jar`，且 cwd 必须是 backend。
#>
param(
    [ValidateSet('default', 'mysql')] [string]$Profile = 'default',
    [switch]$Rebuild,
    [switch]$Reset
)

. (Join-Path $PSScriptRoot 'common.ps1')

Write-Banner "ITGig 后端启动 · profile=$Profile"

if ($Reset) {
    foreach ($d in @((Join-Path $Backend 'data'), (Join-Path $Backend 'uploads'))) {
        if (Test-Path $d) {
            Remove-Item $d -Recurse -Force
            Write-Host "[reset] 已删除 $d" -ForegroundColor Yellow
        }
    }
    Write-Host '[reset] 下次启动将重建表并重新灌入种子数据。' -ForegroundColor Yellow
}

Require-Jar -Force:$Rebuild

Push-Location $Backend
try {
    $javaArgs = @('-jar', 'target\itgig-backend.jar')
    if ($Profile -eq 'mysql') { $javaArgs += '--spring.profiles.active=mysql' }
    Write-Host ''
    Write-Host '  API      : http://localhost:8080/api' -ForegroundColor Green
    Write-Host '  Swagger  : http://localhost:8080/api/swagger-ui.html' -ForegroundColor Green
    Write-Host '  H2 控制台 : http://localhost:8080/h2-console  (JDBC: jdbc:h2:file:./data/itgig, sa/空)' -ForegroundColor Green
    Write-Host '  种子账号  : admin / platform / client01-05 / dev01-08，密码统一 123456' -ForegroundColor Green
    Write-Host ''
    Write-Host '启动中……（Ctrl+C 停止）' -ForegroundColor DarkGray
    & java @javaArgs
}
finally {
    Pop-Location
}
