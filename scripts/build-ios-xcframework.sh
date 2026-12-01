#!/usr/bin/env bash
set -euo pipefail

# Compila campus_core (build mobile padrão, sem legacy-sqlite) como XCFramework
# e gera os bindings Swift + headers C via UniFFI.
#
# Modos suportados:
#   (padrão / --all)  : iOS Device (arm64) + iOS Simulator (arm64 + x86_64)
#   --simulator-only  : apenas iOS Simulator (arm64 no Apple Silicon ou x86_64 no Intel) — ideal para CI rápido
#   --device-only     : apenas iOS Device (aarch64-apple-ios) — ideal para build de .ipa release

MODE="${IOS_XCFRAMEWORK_MODE:-all}"
while [[ $# -gt 0 ]]; do
  case "$1" in
    --simulator-only)
      MODE="simulator-only"
      shift
      ;;
    --device-only)
      MODE="device-only"
      shift
      ;;
    --all)
      MODE="all"
      shift
      ;;
    -h|--help)
      echo "Uso: $0 [--all | --simulator-only | --device-only]"
      exit 0
      ;;
    *)
      echo "Erro: argumento desconhecido '$1'. Use --all, --simulator-only ou --device-only." >&2
      exit 1
      ;;
  esac
done

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"
RUST_CORE_DIR="${REPO_ROOT}/rust-core"
IOS_DIR="${REPO_ROOT}/ios-app"
BUILD_DIR="${REPO_ROOT}/target/ios-xcframework"
HEADERS_DIR="${BUILD_DIR}/headers"
SWIFT_OUT_DIR="${IOS_DIR}/CampusUFOP/CoreFFI/Generated"
XCFRAMEWORK_OUT="${IOS_DIR}/Frameworks/CampusCoreFFI.xcframework"
UNIFFI_CONFIG="${RUST_CORE_DIR}/uniffi.toml"

HOST_ARCH="$(uname -m)"
if [[ "${MODE}" == "simulator-only" ]]; then
  if [[ "${HOST_ARCH}" == "arm64" ]]; then
    TARGETS=("aarch64-apple-ios-sim")
  else
    TARGETS=("x86_64-apple-ios")
  fi
elif [[ "${MODE}" == "device-only" ]]; then
  TARGETS=("aarch64-apple-ios")
else
  TARGETS=(
    "aarch64-apple-ios"
    "aarch64-apple-ios-sim"
    "x86_64-apple-ios"
  )
fi

if ! command -v cargo >/dev/null 2>&1; then
  echo "Erro: 'cargo' não encontrado no PATH." >&2
  exit 1
fi

if ! command -v xcodebuild >/dev/null 2>&1; then
  echo "Erro: 'xcodebuild' não encontrado (necessário macOS com Xcode)." >&2
  exit 1
fi

cd "${REPO_ROOT}"

echo "==> Garantindo targets Rust para iOS (modo: ${MODE})"
for target in "${TARGETS[@]}"; do
  rustup target add "${target}" >/dev/null 2>&1 || true
done

echo "==> Compilando campus_core (sem legacy-sqlite) para targets iOS (release)"
for target in "${TARGETS[@]}"; do
  cargo build -p campus_core --no-default-features --target "${target}" --release
done

rm -rf "${BUILD_DIR}"
mkdir -p "${HEADERS_DIR}" "${SWIFT_OUT_DIR}" "$(dirname "${XCFRAMEWORK_OUT}")"

PRIMARY_TARGET="${TARGETS[0]}"
HOST_LIB="${REPO_ROOT}/target/${PRIMARY_TARGET}/release/libcampus_core.a"

echo "==> Gerando bindings Swift e headers C via uniffi-bindgen (${PRIMARY_TARGET})"
if command -v uniffi-bindgen >/dev/null 2>&1; then
  uniffi-bindgen generate \
    --library "${HOST_LIB}" \
    --language swift \
    --config "${UNIFFI_CONFIG}" \
    --out-dir "${BUILD_DIR}/swift"
else
  cargo run -p campus_core --no-default-features --bin uniffi-bindgen -- generate \
    --library "${HOST_LIB}" \
    --language swift \
    --config "${UNIFFI_CONFIG}" \
    --out-dir "${BUILD_DIR}/swift"
fi

cp "${BUILD_DIR}/swift/"*.swift "${SWIFT_OUT_DIR}/"
cp "${BUILD_DIR}/swift/"*.h "${SWIFT_OUT_DIR}/"
if ls "${BUILD_DIR}/swift/"*.modulemap >/dev/null 2>&1; then
  cp "${BUILD_DIR}/swift/"*.modulemap "${SWIFT_OUT_DIR}/"
  cp "${BUILD_DIR}/swift/"*.modulemap "${HEADERS_DIR}/module.modulemap"
fi
cp "${BUILD_DIR}/swift/"*.h "${HEADERS_DIR}/"

echo "==> Empacotando CampusCoreFFI.xcframework (modo: ${MODE})"
rm -rf "${XCFRAMEWORK_OUT}"

if [[ "${MODE}" == "simulator-only" ]]; then
  xcodebuild -create-xcframework \
    -library "${REPO_ROOT}/target/${PRIMARY_TARGET}/release/libcampus_core.a" \
    -headers "${HEADERS_DIR}" \
    -output "${XCFRAMEWORK_OUT}"
elif [[ "${MODE}" == "device-only" ]]; then
  xcodebuild -create-xcframework \
    -library "${REPO_ROOT}/target/aarch64-apple-ios/release/libcampus_core.a" \
    -headers "${HEADERS_DIR}" \
    -output "${XCFRAMEWORK_OUT}"
else
  echo "==> Criando fat static library para iOS Simulator"
  mkdir -p "${BUILD_DIR}/sim"
  lipo -create \
    "${REPO_ROOT}/target/aarch64-apple-ios-sim/release/libcampus_core.a" \
    "${REPO_ROOT}/target/x86_64-apple-ios/release/libcampus_core.a" \
    -output "${BUILD_DIR}/sim/libcampus_core.a"

  xcodebuild -create-xcframework \
    -library "${REPO_ROOT}/target/aarch64-apple-ios/release/libcampus_core.a" \
    -headers "${HEADERS_DIR}" \
    -library "${BUILD_DIR}/sim/libcampus_core.a" \
    -headers "${HEADERS_DIR}" \
    -output "${XCFRAMEWORK_OUT}"
fi

echo "==> Concluído! XCFramework em: ${XCFRAMEWORK_OUT}"
echo "==> Bindings Swift em: ${SWIFT_OUT_DIR}"
