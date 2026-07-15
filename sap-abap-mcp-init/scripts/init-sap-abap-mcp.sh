#!/usr/bin/env bash
# Copyright 2026 吴德涵, 汪晓丰, 汪刚
#
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy of the License at
#
#     http://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
# See the License for the specific language governing permissions and
# limitations under the License.

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "${SCRIPT_DIR}/.." && pwd)"

detect_os() {
  case "$(uname -s)" in
    Darwin)  echo "macos" ;;
    Linux)   echo "linux" ;;
    MINGW*|MSYS*|CYGWIN*)  echo "windows" ;;
    *)       echo "unknown" ;;
  esac
}

OS="$(detect_os)"
if [[ "${OS}" == "unknown" ]]; then
  echo "Unsupported OS: $(uname -s). Supported: macOS, Linux, Windows (Git Bash)." >&2
  exit 1
fi

require_java17() {
  local java_bin="java"
  [[ "${OS}" == "windows" ]] && java_bin="java.exe"

  if ! command -v "${java_bin}" >/dev/null 2>&1 && ! command -v java >/dev/null 2>&1; then
    echo "Error: Java not found. Please install JDK 17 and ensure it's on PATH." >&2
    exit 1
  fi

  local version_line
  version_line="$(java -version 2>&1 | head -n 1 | tr -d '\r')"
  local major
  major="$(echo "${version_line}" | sed -n 's/.*version "\([0-9]*\).*/\1/p')"

  if [[ -n "${major}" ]] && [[ "${major}" -lt 17 ]]; then
    echo "Error: Java 17+ required, but found version ${major}. Please switch to JDK 17." >&2
    exit 1
  fi
}

require_java17
usage() {
  cat <<'EOF'
Usage: init-sap-abap-mcp.sh <target-dir> [--mode adt|rfc]

Initializes a target directory with sap-abap-mcp runtime assets, examples, metadata, and a mode-aware sap-abap-mcp-lib directory.
EOF
}

check_java_environment() {
  local report_file="${TARGET_DIR}/java-environment-check.result.md"
  local java_version="not found"
  local javac_version="not found"
  local java_home_value="${JAVA_HOME:-unset}"
  local java_status="missing"
  local javac_status="missing"

  if command -v java >/dev/null 2>&1; then
    java_status="available"
    java_version="$(java -version 2>&1 | head -n 1 | tr -d '\r')"
  fi

  if command -v javac >/dev/null 2>&1; then
    javac_status="available"
    javac_version="$(javac -version 2>&1 | tr -d '\r')"
  fi

  mkdir -p "$(dirname "${report_file}")"
  cat > "${report_file}" <<EOF
# Java 环境检测结果

- OS: ${OS}
- java: ${java_status}
- java_version: ${java_version}
- javac: ${javac_status}
- javac_version: ${javac_version}
- JAVA_HOME: ${java_home_value}

## 结论

如果这里显示的 Java 不是 17.x，请先切换到 JDK 17 再继续初始化。
EOF
}

purge_legacy_lib_docs() {
  rm -f "${LIB_DIR}/README.md" "${LIB_DIR}/LICENSE" "${LIB_DIR}/SKILL.md"
  rm -rf "${LIB_DIR}/resources" "${LIB_DIR}/scripts"
  rm -f "${LIB_DIR}/runtime/README.md" "${LIB_DIR}/runtime/jco/README.md"
}

purge_legacy_target_init() {
  rm -rf "${TARGET_DIR}/sap-abap-mcp-init"
}

copy_always() {
  local source_file="$1"
  local target_file="$2"
  cp "${source_file}" "${target_file}"
}

copy_if_exists() {
  local source_file="$1"
  local target_file="$2"
  if [[ -f "${source_file}" ]]; then
    cp "${source_file}" "${target_file}"
  fi
}

discover_built_jar() {
  local bundled_jar="${ROOT_DIR}/runtime/abap-adt-mcp.jar"
  if [[ -f "${bundled_jar}" ]]; then
    echo "${bundled_jar}"
    return 0
  fi

  # Fallback: already copied to target from a previous init
  if [[ -f "${LIB_DIR}/runtime/abap-adt-mcp.jar" ]]; then
    echo "${LIB_DIR}/runtime/abap-adt-mcp.jar"
    return 0
  fi

  echo "Unable to find abap-adt-mcp.jar at ${bundled_jar}. Rebuild the project and copy the jar into runtime/." >&2
  exit 1
}

resolve_java_command() {
  local java_bin="java"
  [[ "${OS}" == "windows" ]] && java_bin="java.exe"

  if [[ -n "${JAVA_HOME:-}" ]] && [[ -x "${JAVA_HOME}/bin/${java_bin}" ]]; then
    echo "${JAVA_HOME}/bin/${java_bin}"
  elif command -v "${java_bin}" >/dev/null 2>&1; then
    command -v "${java_bin}"
  elif [[ "${OS}" != "windows" ]] && command -v java >/dev/null 2>&1; then
    command -v java
  else
    echo "${java_bin}"
  fi
}

populate_runtime_assets() {
  local built_jar
  built_jar="$(discover_built_jar)"
  if [[ "${built_jar}" != "${LIB_DIR}/runtime/abap-adt-mcp.jar" ]]; then
    copy_always "${built_jar}" "${LIB_DIR}/runtime/abap-adt-mcp.jar"
  fi

  if [[ "${MODE}" == "rfc" ]]; then
    copy_if_exists "${ROOT_DIR}/runtime/jco/sapjco3.jar" "${LIB_DIR}/runtime/jco/sapjco3.jar"

    local jco_lib=""
    case "${OS}" in
      macos)   jco_lib="libsapjco3.dylib" ;;
      linux)   jco_lib="libsapjco3.so" ;;
      windows) jco_lib="sapjco3.dll" ;;
    esac
    copy_if_exists "${ROOT_DIR}/runtime/jco/${jco_lib}" "${LIB_DIR}/runtime/jco/${jco_lib}"
  fi
}

copy_prompt_examples() {
  copy_if_exists "${ROOT_DIR}/resources/sap-abap-mcp-prompt-examples.md" "${TARGET_DIR}/sap-abap-mcp-prompt-examples.md"
  copy_if_exists "${ROOT_DIR}/resources/sap-abap-mcp-prompt-examples-v0.0.1.html" "${TARGET_DIR}/sap-abap-mcp-prompt-examples.html"
}

build_mcp_json() {
  local jar_path="${LIB_DIR}/runtime/abap-adt-mcp.jar"
  local jco_path="${LIB_DIR}/runtime/jco"
  local java_cmd
  java_cmd="$(resolve_java_command)"
  local path_sep=":"
  [[ "${OS}" == "windows" ]] && path_sep=";"
  local export_dir="${TARGET_DIR}/sap/sap-code-repository/gm"
  local state_dir="${TARGET_DIR}/.sap-mcp-state"
  local base_url_value="https://your-sap-host:44300"
  local auth_mode_value="basic"
  local client_value="100"
  local user_value="YOUR_USER"
  local password_value="YOUR_PASSWORD"
  local verify_ssl_value="false"

  if [[ "${MODE}" == "rfc" ]]; then
    cat > "${TARGET_DIR}/.mcp.json" <<EOF
{
  "mcpServers": {
    "sap-abap-mcp": {
      "type": "stdio",
      "command": "${java_cmd}",
      "args": [
        "-Djava.library.path=${jco_path}",
        "-jar",
        "${jar_path}",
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
        "SAP_JCO_LIBRARY_DIR": "${jco_path}"
      }
    }
  }
}
EOF
  else
    cat > "${TARGET_DIR}/.mcp.json" <<EOF
{
  "mcpServers": {
    "sap-abap-mcp": {
      "type": "stdio",
      "command": "${java_cmd}",
      "args": [
        "-jar",
        "${jar_path}",
        "--transport=stdio"
      ],
      "env": {
        "SAP_MCP_MODE": "adt",
        "SAP_SYSTEM_ID": "HRD",
        "SAP_HOST": "10.249.22.11",
        "SAP_BASE_URL": "${base_url_value}",
        "SAP_AUTH_MODE": "${auth_mode_value}",
        "SAP_CLIENT": "${client_value}",
        "SAP_USER": "${user_value}",
        "SAP_PASSWORD": "${password_value}",
        "SAP_VERIFY_SSL": "${verify_ssl_value}",
        "SAP_LANG": "ZH",
        "SAP_EXPORT_DIR": "${export_dir}",
        "SAP_STATE_DIR": "${state_dir}"
      }
    }
  }
}
EOF
  fi
}

write_mode_manifest() {
  cat > "${LIB_DIR}/mcp/current-mode.json" <<EOF
{
  "mode": "${MODE}",
  "generated_at": "2026-07-14",
  "mcp_json": "${TARGET_DIR}/.mcp.json",
  "runtime_jar": "${LIB_DIR}/runtime/abap-adt-mcp.jar",
  "jco_library_dir": "${LIB_DIR}/runtime/jco"
}
EOF
}

generate_doc_files() {
  local java_cmd
  java_cmd="$(resolve_java_command)"

  # --- README.md ---
  cat > "${TARGET_DIR}/README.md" <<READMEEOF
# SAP ABAP MCP 工作目录

此目录由 \`sap-abap-mcp-init\` 初始化生成。

## 配置概要

- **模式**：${MODE}
- **MCP 服务器**：\`sap-abap-mcp\`
- **运行库**：\`sap-abap-mcp-lib/\`
- **MCP 配置**：\`.mcp.json\`
- **Java 运行时**：\`${java_cmd}\`

## 使用前必做

编辑 \`.mcp.json\` 中的 \`env\` 字段，填入真实的 SAP 连接信息：

| 环境变量 | 说明 | 示例 |
|---|---|---|
| \`SAP_HOST\` 或 \`SAP_BASE_URL\` | SAP 服务器地址 | \`https://your-sap-host:44300\` |
| \`SAP_CLIENT\` | 客户端号 | \`100\` |
| \`SAP_USER\` | SAP 用户名 | \`YOUR_USER\` |
| \`SAP_PASSWORD\` | SAP 密码 | \`YOUR_PASSWORD\` |

## 验证连接

在 MCP Host（如 Claude Code）中执行以下命令确认连接正常：

$(if [[ "${MODE}" == "adt" ]]; then
  echo '1. `sap_ping` — 检查 ADT 根路径连通性'
  echo '2. `sap_get_system_info` — 获取系统信息'
  echo '3. `sap_get_sap_version` — 读取 SAP 版本信息'
else
  echo '1. `sap_system_info` — 查看系统信息、连通性和登录环境'
  echo '2. `sap_call_rfc` — 调用基础 RFC 函数确认通道可用'
fi)

## 项目源码

完整项目位于父工作区 \`mcp-abap-tools\`，包含源码、构建脚本和功能说明书。
READMEEOF

  # --- CLAUDE.md ---
  cat > "${TARGET_DIR}/CLAUDE.md" <<CLAUDEEOF
# SAP ABAP MCP 工作空间

此目录已配置 SAP ABAP MCP 工具（模式：**${MODE}**）并通过 \`.mcp.json\` 注册到 Claude Code。

## 可用工具

$(if [[ "${MODE}" == "adt" ]]; then
  cat <<ADTTOOLS
### 连接与探测
- \`sap_ping\` — 检查 ADT 根路径连通性
- \`sap_get_system_info\` — 获取系统信息
- \`sap_get_sap_version\` — 读取 SAP 版本信息

### 对象搜索与读取
- \`sap_search_objects\` — 搜索 ABAP 对象（支持类、程序、接口、函数组等）
- \`sap_get_source\` — 读取源代码（自动探测对象类型）
- \`sap_get_class_source\` — 按 class 读取源码
- \`sap_get_program_source\` — 按 program 读取源码
- \`sap_get_metadata\` — 读取对象元数据
- \`sap_get_package_objects\` — 列出 package 中的对象
- \`sap_get_ddic_object\` — 解析 DDIC 对象
- \`sap_where_used\` — 查询对象被引用位置

### 同步
- \`sap_sync_scope\` — 自动探测对象类型并同步源码到本地目录
- \`sap_sync_function_group\` — 显式同步函数组
- \`sap_sync_object\` — 按指定对象类型同步源码
- \`sap_sync_package\` — 同步一个 package 的所有对象
- \`sap_sync_repository\` — 按 package 前缀匹配批量同步
- \`sap_sync_status\` — 查看本地同步状态
- \`sap_sync_recent_changes\` — 查看最近同步变更

### 学习与回滚
- \`sap_learn_from_object\` — 读取 ABAP 对象并沉淀为本地学习卡片
- \`sap_learn_status\` — 查看本地学习统计
- \`sap_learn_recent_discoveries\` — 查看最近学习发现
- \`sap_skill_learn_insight\` — 手工写入知识卡片并创建快照
- \`sap_skill_create_snapshot\` — 为学习/同步状态创建快照
- \`sap_skill_list_snapshots\` — 列出快照
- \`sap_skill_rollback\` — 按快照回滚本地学习或同步状态
- \`sap_skill_changelog\` — 查看本地变更记录

### 修改
- \`sap_resolve_scope\` — 探测名字会被识别成什么对象
- \`sap_check_source\` — 做轻量级源码检查
- \`sap_preview_update\` — 预览源码更新并生成确认令牌
- \`sap_update_and_activate\` — 应用已确认的更新并激活对象
ADTTOOLS
else
  cat <<RFCTOOLS
### 系统
- \`sap_system_info\` — 查看系统信息、连通性和登录环境
- \`sap_switch_system\` — 切换默认系统

### 基础
- \`sap_call_rfc\` — 调用任意 RFC 函数
- \`sap_read_table\` — 读取 SAP 表

### 业务查询
- \`sap_get_cost_center\` — 查询成本中心
- \`sap_get_profit_center\` — 查询利润中心
- \`sap_get_employee\` — 查询员工信息
- \`sap_get_org_units\` — 查询组织单元
RFCTOOLS
fi)

## 上手建议

$(if [[ "${MODE}" == "adt" ]]; then
  echo '### ADT 模式推荐顺序'
  echo ''
  echo '1. **连接确认**：先调 \`sap_ping\` 确认 SAP ADT 根路径可达'
  echo '2. **系统信息**：再调 \`sap_get_system_info\` 确认认证状态'
  echo '3. **对象搜索**：用 \`sap_search_objects\` 查找目标 ABAP 对象'
  echo '4. **读取源码**：用 \`sap_get_source\` 或 \`sap_sync_scope\` 获取源码'
  echo '5. **学习沉淀**：用 \`sap_learn_from_object\` 将理解沉淀为学习卡片'
else
  echo '### RFC 模式推荐顺序'
  echo ''
  echo '1. **确认连接**：先调 \`sap_system_info\` 确认连的是目标系统'
  echo '2. **通道验证**：调 \`sap_call_rfc\` 跑一个基础函数确认通道可用'
  echo '3. **数据查询**：用 \`sap_read_table\` 或业务查询工具读取数据'
  echo ''
  echo '> \`sap_ping\` 只在 ADT 模式下可用，RFC 模式请使用 \`sap_system_info\`。'
fi)

## 注意事项

1. **请先填写凭证**：\`.mcp.json\` 中的 \`SAP_USER\`、\`SAP_PASSWORD\`、\`SAP_CLIENT\` 等环境变量需要填入真实值才能使用。
2. **默认模式 ${MODE}**：此目录配置为 \`${MODE}\` 模式。如需切换，请重新运行初始化脚本并指定 \`--mode\` 参数。
3. **导出目录**：已预创建 `.mcp.json` 中的 `SAP_EXPORT_DIR` 和 `SAP_STATE_DIR`，后续同步可直接落盘。
4. **Java 依赖**：需要 JDK 17 运行此 MCP 服务。
CLAUDEEOF

  # --- AGENTS.md ---
  cat > "${TARGET_DIR}/AGENTS.md" <<AGENTSEOF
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
AGENTSEOF
}

TARGET_DIR="${1:-}"
MODE="adt"

if [[ -z "${TARGET_DIR}" ]]; then
  usage
  exit 1
fi

shift || true
while [[ $# -gt 0 ]]; do
  case "$1" in
    --mode|-m)
      MODE="${2:-}"
      shift 2
      ;;
    adt|rfc)
      MODE="$1"
      shift
      ;;
    *)
      echo "Unknown argument: $1" >&2
      usage
      exit 1
      ;;
  esac
done

if [[ "${MODE}" != "adt" && "${MODE}" != "rfc" ]]; then
  echo "Invalid mode: ${MODE}. Expected adt or rfc." >&2
  exit 1
fi

mkdir -p "${TARGET_DIR}"
TARGET_DIR="$(cd "${TARGET_DIR}" && pwd)"
LIB_DIR="${TARGET_DIR}/sap-abap-mcp-lib"

mkdir -p "${LIB_DIR}"
mkdir -p "${LIB_DIR}/mcp"
mkdir -p "${LIB_DIR}/runtime/jco"
mkdir -p "${TARGET_DIR}/sap/sap-code-repository/gm"
mkdir -p "${TARGET_DIR}/.sap-mcp-state"

purge_legacy_lib_docs
purge_legacy_target_init

populate_runtime_assets
copy_prompt_examples

check_java_environment
write_mode_manifest
build_mcp_json
generate_doc_files

echo "sap-abap-mcp initialized at: ${TARGET_DIR}"
echo "mode: ${MODE}"
echo "library: ${LIB_DIR}"
