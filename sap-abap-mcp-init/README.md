# sap-abap-mcp 初始化包

这个目录就是 `sap-abap-mcp` 的交付产物。你可以把它单独下载下来，当作初始化包使用，目标是让使用者在指定目录里快速得到一套可用的基础资源：

- 版本说明：`0.0.1`
- 许可证：`Apache License 2.0`
- 功能说明书：Markdown + HTML 双版本
- `mcp.json` 配置示例：ADT / RFC 两种模式
- 版权信息：吴德涵、汪晓峰、汪刚
- 初始化脚本：可自动生成目标目录的 `.mcp.json` 和 `sap-abap-mcp-lib`，并支持 adt / rfc 模式切换
- 初始化 skill：引导使用者完成目录准备和配置落地
- Java 环境检测：确认 17 版运行时、`JAVA_HOME` 和 `javac`
- 来源说明：感谢提供 Python 版本源码与使用思路，Java 版基于该知识底座实现

## 目录内容

- `SKILL.md`：初始化 skill 说明
- `scripts/init-sap-abap-mcp.sh`：把资源初始化到用户指定目录（macOS / Linux / Windows Git Bash）
- `scripts/init-sap-abap-mcp.ps1`：Windows PowerShell 初始化脚本（Windows 原生环境）
- `resources/sap-abap-mcp-functional-spec-v0.0.1.md`：功能说明书
- `resources/sap-abap-mcp-functional-spec-v0.0.1.html`：HTML 版说明书
- `resources/mcp-json/*.example.json`：`mcp.json` 示例
- `resources/version.json`：版本信息
- `resources/copyright.txt`：版权信息
- `LICENSE`：Apache 2.0 许可证
- `resources/java-environment-check.md`：Java 环境检查说明
- `sap-abap-mcp-init/`：初始化产物目录，保存 skill、脚本、说明书和版权信息
- `sap-abap-mcp-lib/`：目标目录中生成的纯运行库目录

## 使用方式

1. 选定一个目标目录，例如 `~/workspaces/test-abap`
2. 先运行 Java 环境检测脚本，确认 JDK 17 可用
3. 运行初始化脚本，把基础资源铺到目标目录，并指定 `--mode adt` 或 `--mode rfc`
4. 目标目录里只会生成 `.mcp.json` 和 `sap-abap-mcp-lib/`
5. 仓库内的 `sap-abap-mcp-init/` 负责保存说明书、skill、许可证和示例配置
6. `sap-abap-mcp-lib/` 只负责运行时资产和模式记录
7. `.mcp.json` 会直接引用 `sap-abap-mcp-lib/runtime/` 下的文件
8. 在目标目录启动 MCP Host，验证 `sap_get_sap_version` 或 `sap_get_system_info`

## 设计原则

- 目标目录优先，而不是在项目源码目录里“临时试一下”
- 示例配置尽量贴近真实启动方式
- 文档内容保持和代码实现一致
- 初始化后的目录应当可以直接作为后续开发和接入的起点

## 跨平台支持

初始化脚本会自动检测操作系统，适配 Java 路径和 JCO 本机库。

| 操作系统 | 推荐脚本 | 说明 |
|---|---|---|
| macOS | `init-sap-abap-mcp.sh` | 原生 bash，自动适配 Homebrew 或 `JAVA_HOME` JDK 路径 |
| Linux | `init-sap-abap-mcp.sh` | 原生 bash，自动适配系统 JDK 路径 |
| Windows | `init-sap-abap-mcp.ps1` | 原生 PowerShell，需在 PowerShell 5+ 或 PowerShell Core 7+ 中执行 |
| Windows (Git Bash) | `init-sap-abap-mcp.sh` | 通过 MINGW/MSYS 环境自动检测为 Windows 模式 |

### 平台差异

- **Java 命令**：macOS/Linux 使用 `java`，Windows 使用 `java.exe`
- **路径分隔符**：`-Djava.library.path` 在 Unix 上使用 `:`，Windows 上使用 `;`
- **JCO 本机库**：macOS 使用 `libsapjco3.dylib`，Linux 使用 `libsapjco3.so`，Windows 使用 `sapjco3.dll`
- 初始化脚本会自动检测操作系统并只复制对应的本机库
