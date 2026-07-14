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

# build-runtime.sh — 构建并打包运行时依赖到 sap-abap-mcp-init/runtime/
#
# 用法:
#   cd mcp-abap-tools && bash sap-abap-mcp-init/scripts/build-runtime.sh
#
# 前置条件:
#   - JDK 17
#   - Maven (mvn)
#   - sapjco3.jar + 三个平台的本机库在 lib/ 下

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "${SCRIPT_DIR}/.." && pwd)"
WORKSPACE_ROOT="$(cd "${SCRIPT_DIR}/../.." && pwd)"

echo "==> Building abap-adt-mcp.jar..."
(cd "${WORKSPACE_ROOT}" && mvn -DskipTests package)

echo "==> Locating built jar..."
JAR_PATH="$(find "${WORKSPACE_ROOT}/target" -maxdepth 1 -type f -name 'abap-adt-mcp-*.jar' | sort | tail -n 1)"
if [[ -z "${JAR_PATH}" ]]; then
  echo "ERROR: No jar found under ${WORKSPACE_ROOT}/target/" >&2
  exit 1
fi

echo "==> Populating ${ROOT_DIR}/runtime/..."
mkdir -p "${ROOT_DIR}/runtime/jco"

cp "${JAR_PATH}" "${ROOT_DIR}/runtime/abap-adt-mcp.jar"
chmod 644 "${ROOT_DIR}/runtime/abap-adt-mcp.jar"
echo "  -> runtime/abap-adt-mcp.jar ($(ls -lh "${ROOT_DIR}/runtime/abap-adt-mcp.jar" | awk '{print $5}'))"

if [[ -f "${WORKSPACE_ROOT}/lib/sapjco3.jar" ]]; then
  cp "${WORKSPACE_ROOT}/lib/sapjco3.jar" "${ROOT_DIR}/runtime/jco/sapjco3.jar"
  echo "  -> runtime/jco/sapjco3.jar"
fi
for lib in libsapjco3.dylib libsapjco3.so sapjco3.dll; do
  if [[ -f "${WORKSPACE_ROOT}/lib/${lib}" ]]; then
    cp "${WORKSPACE_ROOT}/lib/${lib}" "${ROOT_DIR}/runtime/jco/${lib}"
    echo "  -> runtime/jco/${lib}"
  fi
done

echo ""
echo "Done. ${ROOT_DIR}/runtime/ is now ready for distribution."
echo "Copy the entire sap-abap-mcp-init/ folder to any machine and run:"
echo "  bash scripts/init-sap-abap-mcp.sh <target-dir> --mode adt"
echo "  # or on Windows:"
echo "  .\scripts\init-sap-abap-mcp.ps1 <target-dir> -Mode adt"