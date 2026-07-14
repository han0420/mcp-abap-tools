# sap-abap-mcp 功能说明书

版本：`0.0.1`

版权信息：

- 汪晓丰
- 汪刚
- 吴德涵

感谢汪晓丰、汪刚提供 Python 版本源码与使用思路；本 Java 版本是在这份知识底座上实现的。

Copyright (c) 2026 吴德涵, 汪晓丰, 汪刚. All rights reserved.

License: Apache License 2.0

## 1. 文档目标

本说明书描述 `sap-abap-mcp` 的基础能力、初始化方式、配置示例和版本约定。该工具面向 SAP ABAP 场景，提供通过 MCP Host 调用的统一入口。

## 2. 产品定位

`sap-abap-mcp` 是一个面向 SAP ABAP 场景的 MCP 工具，支持两种后端模式：

- ADT 模式：通过 SAP ADT HTTP 接口访问 ABAP Repository
- RFC 模式：通过 SAP JCo 直连 SAP 系统

它的目标不是只做“读代码工具”，而是提供一个可以被 Claude Code、Codex、Cursor 等 MCP Host 接入的基础服务。

## 3. 版本说明

当前版本：`0.0.1`

本版本代表初始化基线，适合用于：

- 建立本地连接
- 验证 ADT / RFC 通道
- 读取 SAP 版本和系统信息
- 同步 ABAP 源码到本地目录
- 基础学习、快照和回滚

## 4. 核心能力

### 4.1 ADT 模式能力

- `sap_ping`
- `sap_get_system_info`
- `sap_search_objects`
- `sap_get_source`
- `sap_get_class_source`
- `sap_get_program_source`
- `sap_get_metadata`
- `sap_get_package_objects`
- `sap_get_ddic_object`
- `sap_where_used`
- `sap_resolve_scope`
- `sap_get_sap_version`
- `sap_check_source`
- `sap_sync_scope`
- `sap_sync_function_group`
- `sap_sync_object`
- `sap_sync_package`
- `sap_sync_repository`
- `sap_sync_status`
- `sap_sync_recent_changes`
- `sap_learn_from_object`
- `sap_learn_status`
- `sap_learn_recent_discoveries`
- `sap_skill_learn_insight`
- `sap_skill_create_snapshot`
- `sap_skill_list_snapshots`
- `sap_skill_changelog`
- `sap_skill_rollback`
- `sap_preview_update`
- `sap_update_and_activate`

### 4.2 RFC 模式能力

- `sap_system_info`
- `sap_call_rfc`
- `sap_read_table`
- `sap_switch_system`
- `sap_get_cost_center`
- `sap_get_profit_center`
- `sap_get_employee`
- `sap_get_org_units`

## 5. 初始化目标

初始化包的目标，是让使用者在自己的目录中获得一套可以继续配置和启动的基础资源。

初始化后，目标目录里应该具备：

- 版本信息
- 功能说明书
- HTML 说明书
- `mcp.json` 示例
- 版权声明

## 6. 配置说明

### 6.1 ADT 模式

关键环境变量：

- `SAP_MCP_MODE=adt`
- `SAP_BASE_URL`
- `SAP_AUTH_MODE`
- `SAP_CLIENT`
- `SAP_USER`
- `SAP_PASSWORD`
- `SAP_VERIFY_SSL`
- `SAP_EXPORT_DIR`
- `SAP_STATE_DIR`

### 6.2 RFC 模式

关键环境变量：

- `SAP_MCP_MODE=rfc`
- `SAP_SYSTEM_ID`
- `SAP_HOST`
- `SAP_SYSNR`
- `SAP_CLIENT`
- `SAP_USER`
- `SAP_PASSWORD`
- `SAP_LANG`
- `SAP_JCO_LIBRARY_DIR`

## 7. 初始化步骤

1. 选择一个目标目录
2. 执行初始化脚本
3. 按实际 SAP 环境补全 `.mcp.json`
4. 将 JAR 和 JCo 依赖路径指向当前仓库
5. 启动 MCP Host 并验证系统信息类工具

## 8. 版权信息

本项目源码与设计思路提供人：

- 汪晓丰
- 汪刚
- 吴德涵

同时感谢他们提供 Python 版本源码与使用思路；当前 Java 版本是在该知识底座上实现的。

版权归属：`Copyright (c) 2026 吴德涵, 汪晓丰, 汪刚. All rights reserved.`

许可证：`Apache License 2.0`
