#!/usr/bin/env bash
set -euo pipefail

# OS-aware default Java home
OS="$(uname -s)"
case "${OS}" in
  Darwin)  DEFAULT_JAVA_HOME="/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home" ;;
  Linux)   DEFAULT_JAVA_HOME="/usr/lib/jvm/java-17-openjdk" ;;
  MINGW*|MSYS*|CYGWIN*)  DEFAULT_JAVA_HOME="${JAVA_HOME:-}" ;;
  *)       DEFAULT_JAVA_HOME="" ;;
esac

JAVA17_HOME="${JAVA17_HOME:-${DEFAULT_JAVA_HOME}}"
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
JAR_PATH="${JAR_PATH:-}"

if [[ -z "${JAR_PATH}" ]]; then
  JAR_PATH="$(find "${SCRIPT_DIR}/../target" -maxdepth 1 -type f -name 'abap-adt-mcp-*.jar' | sort | tail -n 1 || true)"
fi

if [[ -z "${JAR_PATH}" ]]; then
  echo "Unable to find a built abap-adt-mcp jar under ${SCRIPT_DIR}/../target. Build the project first or set JAR_PATH." >&2
  exit 1
fi

# Resolve java binary name per OS
JAVA_BIN="java"
case "${OS}" in
  MINGW*|MSYS*|CYGWIN*)  JAVA_BIN="java.exe" ;;
esac

if [[ -n "${JAVA17_HOME}" ]] && [[ -x "${JAVA17_HOME}/bin/${JAVA_BIN}" ]]; then
  exec "${JAVA17_HOME}/bin/${JAVA_BIN}" -jar "${JAR_PATH}" --transport=stdio
else
  exec "${JAVA_BIN}" -jar "${JAR_PATH}" --transport=stdio
fi
