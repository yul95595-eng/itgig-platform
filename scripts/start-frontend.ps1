<#
start-frontend.ps1 —— 一键启动前端开发服务器（Vite，端口 5173）
用法：
    .\scripts\start-frontend.ps1              # 依赖缺失时自动 npm install，然后 vite dev
    .\scripts\start-frontend.ps1 -Install     # 强制重新安装依赖
    .\scripts\start-frontend.ps1 -Build       # 只构建产物（vite build），不起 dev server
说明：
    前端源码里接口基址统一为 '/api'（不含主机端口），由 Vite 的
    server.proxy 把 /api 转发到 http://localhost:8080。因此**必须先起后端**。
    相关配置见 frontend/vite.config.ts（port 5173、changeOrigin、manualChunks）。
#>
param(
    [switch]$Install,
    [switch]$Build
)

. (Join-Path $PSScriptRoot 'common.ps1')

Write-Banner 'ITGig 前端启动'

if (-not (Get-Command npm -ErrorAction SilentlyContinue)) {
    throw '未找到 npm。请安装 Node.js 18+（推荐 20 LTS）后重试。'
}

if ($Install -or -not (Test-Path (Join-Path $Frontend 'node_modules'))) {
    Push-Location $Frontend
    try {
        Write-Host '[npm] 安装依赖中……' -ForegroundColor Yellow
        & npm install
        if ($LASTEXITCODE -ne 0) { throw "npm install 失败，exit=$LASTEXITCODE" }
    }
    finally { Pop-Location }
}

Push-Location $Frontend
try {
    if ($Build) {
        Write-Host '[npm] vite build（产物输出到 frontend/dist）……' -ForegroundColor Cyan
        & npm run build
        if ($LASTEXITCODE -ne 0) { throw "npm run build 失败，exit=$LASTEXITCODE" }
        Write-Host '构建完成，可用 npm run preview 本地预览 dist。' -ForegroundColor Green
        return
    }
    Write-Host ''
    Write-Host '  前端地址 : http://localhost:5173' -ForegroundColor Green
    Write-Host '  接口代理 : /api  ->  http://localhost:8080/api（需先运行 scripts\start-backend.ps1）' -ForegroundColor Green
    Write-Host '  登录入口 : 普通用户端 / 管理后台（admin 账号登录后进后台）' -ForegroundColor Green
    Write-Host ''
    Write-Host '启动中……（Ctrl+C 停止）' -ForegroundColor DarkGray
    & npm run dev
}
finally { Pop-Location }
