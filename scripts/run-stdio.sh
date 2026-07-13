#!/usr/bin/env bash
set -euo pipefail

JAVA17_HOME="${JAVA17_HOME:-/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home}"
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
JAR_PATH="${JAR_PATH:-}"

if [[ -z "${JAR_PATH}" ]]; then
  JAR_PATH="$(find "${SCRIPT_DIR}/../target" -maxdepth 1 -type f -name 'abap-adt-mcp-*.jar' | sort | tail -n 1 || true)"
fi

if [[ -z "${JAR_PATH}" ]]; then
  echo "Unable to find a built abap-adt-mcp jar under ${SCRIPT_DIR}/../target. Build the project first or set JAR_PATH." >&2
  exit 1
fi

exec "$JAVA17_HOME/bin/java" -jar "${JAR_PATH}" --transport=stdio
