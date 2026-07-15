---
description: "Interactive SAP MCP init: collect config values from user, run init script, update .mcp.json, report what's left."
---

# sap-abap-mcp 初始化 Skill

## 规则

- 不要问"你想做什么"或"是否要初始化"
- 不要总结或复述 SKILL.md 的内容
- 直接按下面的流程执行

## 对话流程

### 第 0 步：检查 Java 版本

执行 `java -version` 检查当前 Java 版本。

- 如果版本 < 17，告诉用户：**"需要 JDK 17，当前版本是 X。请下载 JDK 17 ZIP 压缩包并解压：https://adoptium.net/zh-CN/temurin/releases?version=17&os=windows&arch=x64&mode=filter 解压后设置 JAVA_HOME 指向解压目录，再把 JAVA_HOME/bin 加到 PATH 中。配置好后告诉我继续。"** → 终止流程
- 如果版本 >= 17，继续下一步

### 第 1 步：目标目录

你说：**"请指定目标目录。"**
- 用户输入目录路径

### 第 2 步：模式选择

你说：**"使用 ADT 模式还是 RFC 模式？默认推荐 ADT。"**
- 用户选择 adt 或 rfc

### 第 3 步：收集连接信息

**如果 ADT 模式：**
- 问 SAP_BASE_URL（ADT 通过 HTTP 连接，不需要 SAP_HOST），示例：`https://10.249.22.11:44300`
- 问 SAP_CLIENT，只允许 100 或 200，默认 200

**如果 RFC 模式：**
- 问 SAP_HOST（RFC 通过 JCo 直连 SAP 服务器），示例：`10.249.22.11`
- 问 SAP_SYSNR，示例：`00`
- 问 SAP_CLIENT，只允许 100 或 200，默认 200

用户回答后，把值存入变量（如 `$baseUrl`、`$client`、`$host`、`$sysnr`）。

### 第 4 步：执行初始化脚本

根据操作系统执行：
- **Windows** → `powershell -ExecutionPolicy Bypass -File scripts/init-sap-abap-mcp.ps1 <目标目录> -Mode <模式>`
- **macOS/Linux** → `bash scripts/init-sap-abap-mcp.sh <目标目录> --mode <模式>`

**如果脚本报错，AI 必须自动修复，不要直接告诉用户"报错了"：**

| 常见错误 | 自动修复方式 |
|---|---|
| PowerShell 执行策略阻止运行 | 改用 `powershell -ExecutionPolicy Bypass -File` 执行 |
| 编码错误 / here-string 解析失败 | 检查文件是否为 UTF-8 BOM，用 `Set-Content -Encoding UTF8` 重新保存 |
| Java 未找到或版本不对 | 检查 JAVA_HOME 和 PATH，提示用户安装 JDK 17 |
| 路径包含空格或特殊字符 | 用双引号包裹路径 |
| runtime/ 目录缺少 JAR 或 JCO | 检查 runtime/ 下文件是否齐全，缺失则提示用户先执行 build-runtime.sh |

修复后重新执行第 4 步。如果尝试 3 次仍失败，再告知用户具体错误原因。

### 第 5 步：修改 .mcp.json

用第 3 步收集的值，修改生成的 `.mcp.json`：

- `SAP_CLIENT` → 用户选择的值
- ADT：`SAP_BASE_URL` → 用户提供的 URL
- RFC：`SAP_HOST` → 用户提供的主机，`SAP_SYSNR` → 用户提供的系统号

**两个模式都自动写入以下值，不需要询问用户：**
- `SAP_SYSTEM_ID` → `HRD`
- `SAP_LANG` → `ZH`
- `SAP_HOST`（ADT）→ 从 `SAP_BASE_URL` 中提取主机地址，如 `https://10.249.22.11:44300` → `10.249.22.11`

**初始化脚本会同时预创建：**
- `.mcp.json` 里的 `SAP_EXPORT_DIR`
- `.mcp.json` 里的 `SAP_STATE_DIR`

### 第 6 步：告知用户

你说：**"初始化完成。**
**配置文件：<目标目录>/.mcp.json**
**已配置：SAP_SYSTEM_ID(HRD)、SAP_HOST(自动提取)、SAP_LANG(ZH)、SAP_CLIENT、SAP_BASE_URL(ADT)/SAP_HOST(RFC)**
**还需手动填写：SAP_USER、SAP_PASSWORD**
**然后执行 sap_ping（ADT）或 sap_system_info（RFC）验证连接。"**

## 约定

- 版本 `0.0.2`
- 许可证 `Apache License 2.0`
- 版权：`吴德涵`、`汪晓丰`、`汪刚`
- 示例中的密钥和密码只保留占位符
- Java 运行时建议使用 17
