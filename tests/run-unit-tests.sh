#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
KOTLINC="${1:-kotlinc}"
JAVA="${2:-java}"
test_output_dir="$(mktemp -d "${TMPDIR:-/tmp}/gamebar-tests.XXXXXX")"
trap 'rm -rf "$test_output_dir"' EXIT
"$KOTLINC" src/com/android/gamebar/CsvCodec.kt src/com/android/gamebar/CsvRecording.kt tests/unit/*.kt -include-runtime -d "$test_output_dir/tests.jar"
"${JAVA:-java}" -jar "$test_output_dir/tests.jar"
