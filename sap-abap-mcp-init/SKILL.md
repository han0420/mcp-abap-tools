---
name: sap-abap-mcp-init
description: Initialize a target directory with sap-abap-mcp base resources, versioned docs, HTML manual, and MCP JSON examples.
---

# sap-abap-mcp 初始化 Skill

这个 skill 用于把 `sap-abap-mcp` 的基础资料初始化到**用户指定的目录**，并自动生成可直接使用的 `.mcp.json` 和 `sap-abap-mcp-lib`。`sap-abap-mcp-init` 本身是交付产物目录，保留在仓库中，但不会复制到运行时目录。

在真正写入初始化资源之前，这个 skill 还会先做 Java 环境检测，确认本机具备最基本的运行条件。

这个 skill 支持在初始化时选择模式，也支持通过重新执行初始化脚本来切换模式。

## 你要交付什么

- 功能说明书
- HTML 说明书
- `mcp.json` 配置示例
- 版本信息
- 版权信息
- 初始化脚本可执行入口
- Java 环境检测结果
- 生成的 `.mcp.json`
- 生成的 `sap-abap-mcp-lib`
- 自动复制到位的 runtime 产物

## 初始化流程

1. 让使用者指定一个目标目录
2. 让使用者选择模式：`adt` 或 `rfc`
3. 检查 Java 17、`JAVA_HOME`、`java -version` 和 `javac` 是否可用
4. 将 `resources/` 中的基础文件保留在仓库内的 `sap-abap-mcp-init`，并在初始化时生成目标目录所需的运行信息
5. 自动把可执行 JAR 复制到 `sap-abap-mcp-lib/runtime/abap-adt-mcp.jar`
6. 在 RFC 模式下自动把 `sapjco3.jar` 和可用的本机动态库复制到 `sap-abap-mcp-lib/runtime/jco`
7. 在目标目录创建或更新 `.mcp.json`，并让它指向 `sap-abap-mcp-lib/runtime`
8. 提醒使用者补齐 SAP 主机、客户端、账号和密码
9. 提醒使用者先验证 `sap_get_system_info` 或 `sap_get_sap_version`

## 约定

- 版本固定为 `0.0.1`
- 许可证固定为 `Apache License 2.0`
- 版权信息必须包含：`吴德涵`、`汪晓峰`、`汪刚`
- 示例中的密钥和密码只保留占位符
- 目标目录应该是使用者实际准备用来运行 MCP 的目录
- 交付产物目录保留为仓库内的 `sap-abap-mcp-init`
- 运行时目标目录只保留 `.mcp.json` 和 `sap-abap-mcp-lib`
- Java 运行时建议使用 17
- RFC 模式还应确认 `sapjco3.jar` 和本机动态库目录可用
- 初始化脚本会优先复用仓库里的 `target/` 和 `lib/` 产物，减少手工搬运

## 推荐使用方式

- **macOS / Linux / Windows (Git Bash)**：优先执行 `scripts/init-sap-abap-mcp.sh`，因为它会把资源一次性铺到指定目录，并保留已有配置。
- **Windows 原生环境**：执行 `scripts/init-sap-abap-mcp.ps1`，用法与 bash 脚本一致。
- 如果要切换模式，直接再次执行脚本并传入新的 `--mode` 值即可。

## 初始化后检查点

- `java -version` 是否返回 17.x
- `javac -version` 是否可用
- `JAVA_HOME` 是否设置到可用 JDK
- 目标目录里是否出现 `.mcp.json`
- 目标目录里是否只出现 `.mcp.json` 和 `sap-abap-mcp-lib`
- 目标目录里是否出现 `sap-abap-mcp-lib`
- `sap-abap-mcp-lib/mcp/current-mode.json` 是否记录了当前模式
- `sap-abap-mcp-lib/runtime/abap-adt-mcp.jar` 是否已自动复制到位
- 目标目录里是否存在 `java-environment-check.result.md`
- 是否存在版本说明和 HTML 说明书
- 是否存在 `LICENSE` 文件
- `mcp.json` 的 `command` 和 `args` 是否指向正确的 JAR
- 环境变量是否已切换到 ADT 或 RFC 对应模式
