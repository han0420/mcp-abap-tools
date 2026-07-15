<#
.SYNOPSIS
  Initialize a target directory with sap-abap-mcp runtime assets.
.DESCRIPTION
  Detects Windows OS, resolves Java, copies JCO native libraries, and generates .mcp.json.
  Mirrors the functionality of init-sap-abap-mcp.sh for Windows native environments.
.PARAMETER TargetDir
  Absolute path to the target directory.
.PARAMETER Mode
  "adt" (default) or "rfc"
#>
param(
  [Parameter(Mandatory=$true, Position=0)]
  [string]$TargetDir,
  [Parameter(Position=1)]
  [ValidateSet("adt", "rfc")]
  [string]$Mode = "adt"
)

$ErrorActionPreference = 'Stop'

# --- Paths derived from script location ---
$ScriptDir = $PSScriptRoot
if (-not $ScriptDir) {
  $ScriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
}
$RootDir = Split-Path -Parent $ScriptDir

# --- OS detection ---
function Detect-OS {
  $platform = [System.Environment]::OSVersion.Platform
  switch ($platform) {
    "Win32NT" { return "windows" }
    "Unix" {
      $uname = & uname -s 2>$null
      if ($uname -eq "Darwin") { return "macos" }
      if ($uname -eq "Linux")  { return "linux" }
      return "unknown"
    }
    "MacOSX" { return "macos" }
    default  { return "unknown" }
  }
}

$OS = Detect-OS
if ($OS -eq "unknown") {
  Write-Error "Unsupported OS: $([System.Environment]::OSVersion). Supported: Windows, macOS, Linux."
  exit 1
}

# --- Java 17 requirement check ---
function Require-Java17 {
  $javaBin = if ($OS -eq "windows") { "java.exe" } else { "java" }
  $javaCmd = Get-Command $javaBin -ErrorAction SilentlyContinue
  if (-not $javaCmd) { $javaCmd = Get-Command "java" -ErrorAction SilentlyContinue }
  if (-not $javaCmd) {
    Write-Error "Java not found. Please install JDK 17 and ensure it's on PATH."
    exit 1
  }
  try {
    # Use .NET Process to capture stderr reliably (2>&1 in PowerShell can produce ErrorRecord objects)
    $psi = New-Object System.Diagnostics.ProcessStartInfo
    $psi.FileName = $javaCmd.Source
    $psi.Arguments = "-version"
    $psi.RedirectStandardError = $true
    $psi.UseShellExecute = $false
    $p = [System.Diagnostics.Process]::Start($psi)
    $stderr = $p.StandardError.ReadToEnd()
    $p.WaitForExit()
    $versionLine = ($stderr -split "`r`n")[0]
    if ($versionLine -match 'version "(\d+)') {
      $major = [int]$Matches[1]
      if ($major -lt 17) {
        Write-Error "Java 17+ required, but found version $major. Please switch to JDK 17."
        exit 1
      }
    }
  } catch {
    Write-Error "Unable to detect Java version: $_"
    exit 1
  }
}

Require-Java17

# --- Java command resolution ---
function Resolve-JavaCommand {
  $javaBin = if ($OS -eq "windows") { "java.exe" } else { "java" }

  $javaHome = $env:JAVA_HOME
  if ($javaHome) {
    $javaHome = $javaHome.TrimEnd('\').TrimEnd('/')
  }

  if ($javaHome -and (Test-Path "$javaHome/bin/$javaBin")) {
    return "$javaHome/bin/$javaBin"
  }

  $fromPath = Get-Command $javaBin -ErrorAction SilentlyContinue
  if ($fromPath) { return $fromPath.Source }

  if ($OS -ne "windows") {
    $fromPath = Get-Command "java" -ErrorAction SilentlyContinue
    if ($fromPath) { return $fromPath.Source }
  }

  return $javaBin
}

# --- Java environment check ---
function Check-JavaEnvironment {
  param([string]$TargetDir)

  $reportFile = Join-Path $TargetDir "java-environment-check.result.md"
  $javaVersion = "not found"
  $javacVersion = "not found"
  $javaHomeValue = if ($env:JAVA_HOME) { $env:JAVA_HOME } else { "unset" }
  $javaStatus = "missing"
  $javacStatus = "missing"

  $javaCmd = Get-Command "java.exe" -ErrorAction SilentlyContinue
  if (-not $javaCmd) { $javaCmd = Get-Command "java" -ErrorAction SilentlyContinue }
  if ($javaCmd) {
    $javaStatus = "available"
    try {
      $javaVersion = (& $javaCmd.Source -version 2>&1) | Select-Object -First 1
    } catch { }
  }

  $javacCmd = Get-Command "javac.exe" -ErrorAction SilentlyContinue
  if (-not $javacCmd) { $javacCmd = Get-Command "javac" -ErrorAction SilentlyContinue }
  if ($javacCmd) {
    $javacStatus = "available"
    try {
      $javacVersion = (& $javacCmd.Source -version 2>&1) | Select-Object -First 1
    } catch { }
  }

  $reportContent = @"
# Java 环境检测结果

- OS: $OS
- java: $javaStatus
- java_version: $javaVersion
- javac: $javacStatus
- javac_version: $javacVersion
- JAVA_HOME: $javaHomeValue

## 结论

如果这里显示的 Java 不是 17.x，请先切换到 JDK 17 再继续初始化。
"@
  $null = New-Item -ItemType Directory -Force (Split-Path $reportFile -Parent)
  Set-Content -Path $reportFile -Value $reportContent -Encoding UTF8
}

# --- Legacy cleanup ---
function Purge-LegacyLibDocs {
  param([string]$LibDir)
  $paths = @(
    "README.md", "LICENSE", "SKILL.md",
    "resources", "scripts",
    "runtime/README.md", "runtime/jco/README.md"
  )
  foreach ($p in $paths) {
    $full = Join-Path $LibDir $p
    if (Test-Path $full) {
      Remove-Item -Recurse -Force $full -ErrorAction SilentlyContinue
    }
  }
}

function Purge-LegacyTargetInit {
  param([string]$TargetDir)
  $initDir = Join-Path $TargetDir "sap-abap-mcp-init"
  if (Test-Path $initDir) {
    Remove-Item -Recurse -Force $initDir
  }
}

# --- File copy helpers ---
function Copy-Always {
  param([string]$Source, [string]$Destination)
  Copy-Item -Path $Source -Destination $Destination -Force
}

function Copy-IfExists {
  param([string]$Source, [string]$Destination)
  if (Test-Path $Source) {
    Copy-Item -Path $Source -Destination $Destination -Force
  }
}

# --- Jar discovery ---
function Discover-BuiltJar {
  $bundledJar = Join-Path $RootDir "runtime/abap-adt-mcp.jar"
  if (Test-Path $bundledJar) { return $bundledJar }

  # Fallback: already copied to target from a previous init
  $localJar = Join-Path $LibDir "runtime/abap-adt-mcp.jar"
  if (Test-Path $localJar) { return $localJar }

  throw "Unable to find abap-adt-mcp.jar at $bundledJar. Rebuild the project and copy the jar into runtime/."
}

# --- Runtime assets ---
function Populate-RuntimeAssets {
  $builtJar = Discover-BuiltJar
  $targetJar = Join-Path $LibDir "runtime/abap-adt-mcp.jar"
  if ($builtJar -ne $targetJar) {
    Copy-Always -Source $builtJar -Destination $targetJar
  }

  if ($Mode -eq "rfc") {
    Copy-IfExists -Source (Join-Path $RootDir "runtime/jco/sapjco3.jar") `
                  -Destination (Join-Path $LibDir "runtime/jco/sapjco3.jar")

    $jcoLib = switch ($OS) {
      "windows" { "sapjco3.dll" }
      "macos"   { "libsapjco3.dylib" }
      "linux"   { "libsapjco3.so" }
      default   { $null }
    }
    if ($jcoLib) {
      Copy-IfExists -Source (Join-Path $RootDir "runtime/jco/$jcoLib") `
                    -Destination (Join-Path $LibDir "runtime/jco/$jcoLib")
    }
  }
}

function Copy-PromptExamples {
  $sourceMd = Join-Path $RootDir "resources/sap-abap-mcp-prompt-examples.md"
  $destinationMd = Join-Path $TargetDir "sap-abap-mcp-prompt-examples.md"
  if (Test-Path $sourceMd) {
    Copy-Item -Path $sourceMd -Destination $destinationMd -Force
  }
  $source = Join-Path $RootDir "resources/sap-abap-mcp-prompt-examples-v0.0.1.html"
  $destination = Join-Path $TargetDir "sap-abap-mcp-prompt-examples.html"
  if (Test-Path $source) {
    Copy-Item -Path $source -Destination $destination -Force
  }
}

# --- MCP JSON generation ---
function Build-McpJson {
  $jarPath = Join-Path $LibDir "runtime/abap-adt-mcp.jar"
  $jcoPath = Join-Path $LibDir "runtime/jco"
  $javaCmd = Resolve-JavaCommand

  $rfcJson = @"
{
  "mcpServers": {
    "sap-abap-mcp": {
      "type": "stdio",
      "command": "$javaCmd",
      "args": [
        "-Djava.library.path=$jcoPath",
        "-jar",
        "$jarPath",
        "--transport=stdio"
      ],
      "env": {
        "SAP_MCP_MODE": "rfc",
        "SAP_SYSTEM_ID": "HRD",
        "SAP_HOST": "10.249.22.11",
        "SAP_SYSNR": "00",
        "SAP_CLIENT": "200",
        "SAP_USER": "YOUR_USER",
        "SAP_PASSWORD": "YOUR_PASSWORD",
        "SAP_LANG": "ZH",
        "SAP_JCO_LIBRARY_DIR": "$jcoPath"
      }
    }
  }
}
"@

  $adtJson = @"
{
  "mcpServers": {
    "sap-abap-mcp": {
      "type": "stdio",
      "command": "$javaCmd",
      "args": [
        "-jar",
        "$jarPath",
        "--transport=stdio"
      ],
      "env": {
        "SAP_MCP_MODE": "adt",
        "SAP_SYSTEM_ID": "HRD",
        "SAP_HOST": "10.249.22.11",
        "SAP_BASE_URL": "https://your-sap-host:44300",
        "SAP_AUTH_MODE": "basic",
        "SAP_CLIENT": "100",
        "SAP_USER": "YOUR_USER",
        "SAP_PASSWORD": "YOUR_PASSWORD",
        "SAP_VERIFY_SSL": "false",
        "SAP_LANG": "ZH",
        "SAP_EXPORT_DIR": "$(Join-Path $TargetDir 'sap/sap-code-repository/gm')",
        "SAP_STATE_DIR": "$(Join-Path $TargetDir '.sap-mcp-state')"
      }
    }
  }
}
"@

  if ($Mode -eq "rfc") { $json = $rfcJson } else { $json = $adtJson }
  Set-Content -Path (Join-Path $TargetDir ".mcp.json") -Value $json -Encoding UTF8
}

# --- Mode manifest ---
function Write-ModeManifest {
  $manifest = @"
{
  "mode": "$Mode",
  "generated_at": "$(Get-Date -Format 'yyyy-MM-dd')",
  "mcp_json": "$(Join-Path $TargetDir '.mcp.json')",
  "runtime_jar": "$(Join-Path $LibDir 'runtime/abap-adt-mcp.jar')",
  "jco_library_dir": "$(Join-Path $LibDir 'runtime/jco')"
}
"@
  Set-Content -Path (Join-Path $LibDir "mcp/current-mode.json") -Value $manifest -Encoding UTF8
}

# --- Documentation generation ---
function Generate-DocFiles {
  $javaCmd = Resolve-JavaCommand

  $adtVerifySteps = @"
1. `sap_ping` — 检查 ADT 根路径连通性
2. `sap_get_system_info` — 获取系统信息
3. `sap_get_sap_version` — 读取 SAP 版本信息
"@
  $rfcVerifySteps = @"
1. `sap_system_info` — 查看系统信息、连通性和登录环境
2. `sap_call_rfc` — 调用基础 RFC 函数确认通道可用
"@
  if ($Mode -eq "adt") { $verifySteps = $adtVerifySteps } else { $verifySteps = $rfcVerifySteps }

  $readmeContent = @"
# SAP ABAP MCP 工作目录

此目录由 `sap-abap-mcp-init` 初始化生成。

## 配置概要

- **模式**：$Mode
- **MCP 服务器**：`sap-abap-mcp`
- **运行库**：`sap-abap-mcp-lib/`
- **MCP 配置**：`.mcp.json`
- **Java 运行时**：`$javaCmd`

## 使用前必做

编辑 `.mcp.json` 中的 `env` 字段，填入真实的 SAP 连接信息：

| 环境变量 | 说明 | 示例 |
|---|---|---|
| `SAP_HOST` 或 `SAP_BASE_URL` | SAP 服务器地址 | `https://your-sap-host:44300` |
| `SAP_CLIENT` | 客户端号 | `100` |
| `SAP_USER` | SAP 用户名 | `YOUR_USER` |
| `SAP_PASSWORD` | SAP 密码 | `YOUR_PASSWORD` |

## 验证连接

在 MCP Host（如 Claude Code）中执行以下命令确认连接正常：

$verifySteps

## 项目源码

完整项目位于父工作区 `mcp-abap-tools`，包含源码、构建脚本和功能说明书。
"@
  Set-Content -Path (Join-Path $TargetDir "README.md") -Value $readmeContent -Encoding UTF8

  # --- CLAUDE.md ---
  $adtTools = @"
### 连接与探测
- `sap_ping` — 检查 ADT 根路径连通性
- `sap_get_system_info` — 获取系统信息
- `sap_get_sap_version` — 读取 SAP 版本信息

### 对象搜索与读取
- `sap_search_objects` — 搜索 ABAP 对象（支持类、程序、接口、函数组等）
- `sap_get_source` — 读取源代码（自动探测对象类型）
- `sap_get_class_source` — 按 class 读取源码
- `sap_get_program_source` — 按 program 读取源码
- `sap_get_metadata` — 读取对象元数据
- `sap_get_package_objects` — 列出 package 中的对象
- `sap_get_ddic_object` — 解析 DDIC 对象
- `sap_where_used` — 查询对象被引用位置

### 同步
- `sap_sync_scope` — 自动探测对象类型并同步源码到本地目录
- `sap_sync_function_group` — 显式同步函数组
- `sap_sync_object` — 按指定对象类型同步源码
- `sap_sync_package` — 同步一个 package 的所有对象
- `sap_sync_repository` — 按 package 前缀匹配批量同步
- `sap_sync_status` — 查看本地同步状态
- `sap_sync_recent_changes` — 查看最近同步变更

### 学习与回滚
- `sap_learn_from_object` — 读取 ABAP 对象并沉淀为本地学习卡片
- `sap_learn_status` — 查看本地学习统计
- `sap_learn_recent_discoveries` — 查看最近学习发现
- `sap_skill_learn_insight` — 手工写入知识卡片并创建快照
- `sap_skill_create_snapshot` — 为学习/同步状态创建快照
- `sap_skill_list_snapshots` — 列出快照
- `sap_skill_rollback` — 按快照回滚本地学习或同步状态
- `sap_skill_changelog` — 查看本地变更记录

### 修改
- `sap_resolve_scope` — 探测名字会被识别成什么对象
- `sap_check_source` — 做轻量级源码检查
- `sap_preview_update` — 预览源码更新并生成确认令牌
- `sap_update_and_activate` — 应用已确认的更新并激活对象
"@
  $rfcTools = @"
### 系统
- `sap_system_info` — 查看系统信息、连通性和登录环境
- `sap_switch_system` — 切换默认系统

### 基础
- `sap_call_rfc` — 调用任意 RFC 函数
- `sap_read_table` — 读取 SAP 表

### 业务查询
- `sap_get_cost_center` — 查询成本中心
- `sap_get_profit_center` — 查询利润中心
- `sap_get_employee` — 查询员工信息
- `sap_get_org_units` — 查询组织单元
"@
  if ($Mode -eq "adt") { $tools = $adtTools } else { $tools = $rfcTools }

  $adtGettingStarted = @"
### ADT 模式推荐顺序

1. **连接确认**：先调 `sap_ping` 确认 SAP ADT 根路径可达
2. **系统信息**：再调 `sap_get_system_info` 确认认证状态
3. **对象搜索**：用 `sap_search_objects` 查找目标 ABAP 对象
4. **读取源码**：用 `sap_get_source` 或 `sap_sync_scope` 获取源码
5. **学习沉淀**：用 `sap_learn_from_object` 将理解沉淀为学习卡片
"@
  $rfcGettingStarted = @"
### RFC 模式推荐顺序

1. **确认连接**：先调 `sap_system_info` 确认连的是目标系统
2. **通道验证**：调 `sap_call_rfc` 跑一个基础函数确认通道可用
3. **数据查询**：用 `sap_read_table` 或业务查询工具读取数据

> `sap_ping` 只在 ADT 模式下可用，RFC 模式请使用 `sap_system_info`。
"@
  if ($Mode -eq "adt") { $gettingStarted = $adtGettingStarted } else { $gettingStarted = $rfcGettingStarted }

  $claudeContent = @"
# SAP ABAP MCP 工作空间

此目录已配置 SAP ABAP MCP 工具（模式：**$Mode**）并通过 `.mcp.json` 注册到 Claude Code。

## 可用工具

$tools

## 上手建议

$gettingStarted

## 注意事项

1. **请先填写凭证**：`.mcp.json` 中的 `SAP_USER`、`SAP_PASSWORD`、`SAP_CLIENT` 等环境变量需要填入真实值才能使用。
2. **默认模式 $Mode**：此目录配置为 `$Mode` 模式。如需切换，请重新运行初始化脚本并指定 `-Mode` 参数。
3. **导出目录**：已预创建 `.mcp.json` 中的 `SAP_EXPORT_DIR` 和 `SAP_STATE_DIR`，后续同步可直接落盘。
4. **Java 依赖**：需要 JDK 17 运行此 MCP 服务。
"@
  Set-Content -Path (Join-Path $TargetDir "CLAUDE.md") -Value $claudeContent -Encoding UTF8

  # --- AGENTS.md ---
  $agentsContent = @"
# SAP ABAP MCP Agents

此文件定义了用于此 MCP 工作空间的 AI 代理。

## sap-consultant

通用 SAP ABAP MCP 顾问，可帮助完成以下任务：

- 连接和验证 SAP 系统
- 搜索和读取 ABAP 对象源码
- 同步 ABAP 对象到本地目录
- 学习 ABAP 模式并创建知识卡片
- 查询 RFC 数据和业务对象

当你需要操作 SAP 系统时，优先使用此代理。

如果是 ADT 模式，优先使用已预创建的 `SAP_EXPORT_DIR` 做同步落盘。
"@
  Set-Content -Path (Join-Path $TargetDir "AGENTS.md") -Value $agentsContent -Encoding UTF8
}

# ========== Main ==========

if (-not $TargetDir) {
  Write-Host "Usage: .\init-sap-abap-mcp.ps1 <target-dir> [-Mode adt|rfc]"
  exit 1
}

$TargetDir = [System.IO.Path]::GetFullPath($TargetDir)
$LibDir = Join-Path $TargetDir "sap-abap-mcp-lib"

$null = New-Item -ItemType Directory -Force $TargetDir
$null = New-Item -ItemType Directory -Force $LibDir
$null = New-Item -ItemType Directory -Force (Join-Path $LibDir "mcp")
$null = New-Item -ItemType Directory -Force (Join-Path $LibDir "runtime/jco")
$null = New-Item -ItemType Directory -Force (Join-Path $TargetDir "sap/sap-code-repository/gm")
$null = New-Item -ItemType Directory -Force (Join-Path $TargetDir ".sap-mcp-state")

Purge-LegacyLibDocs -LibDir $LibDir
Purge-LegacyTargetInit -TargetDir $TargetDir

Populate-RuntimeAssets
Copy-PromptExamples
Check-JavaEnvironment -TargetDir $TargetDir
Write-ModeManifest
Build-McpJson
Generate-DocFiles

Write-Host "sap-abap-mcp initialized at: $TargetDir"
Write-Host "mode: $Mode"
Write-Host "library: $LibDir"
