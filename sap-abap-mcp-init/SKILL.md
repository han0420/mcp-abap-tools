---
name: sap-abap-mcp-init
description: Initialize a target directory with sap-abap-mcp base resources, versioned docs, HTML manual, and MCP JSON examples.
---

# sap-abap-mcp 初始化 Skill

当用户要求初始化 sap-abap-mcp 时，直接执行以下流程，不要问用户"想做什么"。

## 执行步骤

1. 让用户指定一个目标目录
2. 让用户选择模式：`adt` 或 `rfc`
3. 执行对应的初始化脚本：
   - **Windows** → `scripts/init-sap-abap-mcp.ps1 <目标目录> -Mode <模式>`
   - **macOS / Linux** → `bash scripts/init-sap-abap-mcp.sh <目标目录> --mode <模式>`
4. 确认目标目录生成了 `.mcp.json` 和 `sap-abap-mcp-lib/`
5. 提醒用户：
   - 编辑 `.mcp.json` 中的 `SAP_USER`、`SAP_PASSWORD`、`SAP_CLIENT` 等环境变量
   - 先执行 `sap_ping`（ADT）或 `sap_system_info`（RFC）验证连接

## 约定

- 版本固定为 `0.0.1`
- 许可证固定为 `Apache License 2.0`
- 版权信息必须包含：`吴德涵`、`汪晓丰`、`汪刚`
- 示例中的密钥和密码只保留占位符
- 目标目录应该是使用者实际准备用来运行 MCP 的目录
- 交付产物目录保留为仓库内的 `sap-abap-mcp-init`
- 运行时目标目录只保留 `.mcp.json` 和 `sap-abap-mcp-lib`
- Java 运行时建议使用 17
