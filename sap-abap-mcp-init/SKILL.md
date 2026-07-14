---
name: sap-abap-mcp-init
description: "Run initialization: ask target dir + mode (adt/rfc), then execute the init script."
---

# sap-abap-mcp 初始化 Skill

## 规则

- 不要问"你想做什么"或"是否要初始化"
- 不要总结或复述 SKILL.md 的内容
- 直接按下面的流程执行

## 对话流程

1. 你说：**"请指定目标目录"**
   - 用户输入目录路径

2. 你说：**"使用 ADT 模式还是 RFC 模式？"**
   - 用户选择，默认 adt

3. 根据操作系统执行脚本：
   - **Windows** → `scripts/init-sap-abap-mcp.ps1 <目标目录> -Mode <模式>`
   - **macOS/Linux** → `bash scripts/init-sap-abap-mcp.sh <目标目录> --mode <模式>`

4. 确认目标目录生成了 `.mcp.json` 和 `sap-abap-mcp-lib/`

5. 你说：**"初始化完成。请编辑 .mcp.json 中的 SAP_USER、SAP_PASSWORD、SAP_CLIENT 等环境变量，然后执行 sap_ping（ADT）或 sap_system_info（RFC）验证连接。"**

## 约定

- 版本 `0.0.1`
- 许可证 `Apache License 2.0`
- 版权：`吴德涵`、`汪晓丰`、`汪刚`
- 示例中的密钥和密码只保留占位符
- Java 运行时建议使用 17
