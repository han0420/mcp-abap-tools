#!/usr/bin/env bash
# Copyright 2026 吴德涵, 汪晓峰, 汪刚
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
WORKSPACE_ROOT="$(cd "${SCRIPT_DIR}/../.." && pwd)"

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
  local jar_path
  if [[ -f "${LIB_DIR}/runtime/abap-adt-mcp.jar" ]]; then
    echo "${LIB_DIR}/runtime/abap-adt-mcp.jar"
    return 0
  fi

  jar_path="$(find "${WORKSPACE_ROOT}/target" -maxdepth 1 -type f -name 'abap-adt-mcp-*.jar' | sort | tail -n 1 || true)"
  if [[ -n "${jar_path}" ]]; then
    echo "${jar_path}"
    return 0
  fi

  if command -v mvn >/dev/null 2>&1; then
    (cd "${WORKSPACE_ROOT}" && mvn -DskipTests package >/dev/null)
    jar_path="$(find "${WORKSPACE_ROOT}/target" -maxdepth 1 -type f -name 'abap-adt-mcp-*.jar' | sort | tail -n 1 || true)"
    if [[ -n "${jar_path}" ]]; then
      echo "${jar_path}"
      return 0
    fi
  fi

  echo "Unable to find a built abap-adt-mcp jar under ${ROOT_DIR}/target. Build the project first." >&2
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
    copy_if_exists "${WORKSPACE_ROOT}/lib/sapjco3.jar" "${LIB_DIR}/runtime/jco/sapjco3.jar"

    local jco_lib=""
    case "${OS}" in
      macos)   jco_lib="libsapjco3.dylib" ;;
      linux)   jco_lib="libsapjco3.so" ;;
      windows) jco_lib="sapjco3.dll" ;;
    esac
    copy_if_exists "${WORKSPACE_ROOT}/lib/${jco_lib}" "${LIB_DIR}/runtime/jco/${jco_lib}"
  fi
}

build_mcp_json() {
  local jar_path="${LIB_DIR}/runtime/abap-adt-mcp.jar"
  local jco_path="${LIB_DIR}/runtime/jco"
  local java_cmd
  java_cmd="$(resolve_java_command)"
  local path_sep=":"
  [[ "${OS}" == "windows" ]] && path_sep=";"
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
        "SAP_BASE_URL": "${base_url_value}",
        "SAP_AUTH_MODE": "${auth_mode_value}",
        "SAP_CLIENT": "${client_value}",
        "SAP_USER": "${user_value}",
        "SAP_PASSWORD": "${password_value}",
        "SAP_VERIFY_SSL": "${verify_ssl_value}"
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

purge_legacy_lib_docs
purge_legacy_target_init

populate_runtime_assets

check_java_environment
write_mode_manifest
build_mcp_json

echo "sap-abap-mcp initialized at: ${TARGET_DIR}"
echo "mode: ${MODE}"
echo "library: ${LIB_DIR}"
