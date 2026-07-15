# SAP ABAP MCP 提示词示例

这份文档是给 Claude Code / 其他 AI Host 直接引用的示例集。  
它的目标不是解释工具本身，而是给出可以直接照着写的 prompt 模板，尤其适用于：

- 同步函数组并分析其中的函数模块
- 同步后确认 `sap_sync_status`
- 读取函数模块源码时绕开 `sap_get_source` 的对象类型限制
- 让 AI 明确区分“函数组名”和“函数模块名”

## 同步函数组模板

```text
用 SAP ABAP MCP 工具同步函数组 ZDTDHR_BFG_PY15 到本地，然后分析其中的函数模块 ZFM_DTDHR_PY_RGCB017。

步骤：
1. 用 sap_sync_function_group 同步函数组 ZDTDHR_BFG_PY15
2. 用 sap_sync_status 确认同步成功（检查 fileCount 和 written）
3. 用 sap_get_source 读取函数模块 ZFM_DTDHR_PY_RGCB017
   注意：如果是函数模块，sap_get_source 可能报 404，因为它更适合 CLASS/PROGRAM。
   此时改读本地同步后的 .abap 文件
4. 基于源码给出功能总结：接口参数、核心逻辑、依赖表、一句话用途
```

## 同步后校验模板

```text
请先同步函数组 ZDTDHR_BFG_PY15，然后用 sap_sync_status 检查是否真的写入本地。

我只接受以下两个条件都满足：
- written = true
- fileCount > 0

如果状态不满足，请先说明卡在哪一步，再继续排查。
```

## 函数模块分析模板

```text
请分析函数模块 ZFM_DTDHR_PY_RGCB017。
先同步它所属的函数组，再从本地 .abap 文件阅读源码。

输出请包含：
1. 接口参数
2. 核心逻辑
3. 依赖表
4. 一句话用途
```

## 关键提醒

1. `sap_sync_function_group` 的参数是函数组名，不是函数模块名。
2. 函数模块通常不要直接依赖 `sap_get_source`，而是先同步函数组，再读本地文件。
3. 同步完成后一定先看 `sap_sync_status`，确认 `written: true` 和 `fileCount`。
4. 如果不确定函数模块属于哪个函数组，先到 SAP 里查归属，不要靠猜。
