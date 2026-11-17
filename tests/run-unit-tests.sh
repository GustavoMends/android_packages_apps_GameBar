#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
KOTLINC="${1:-kotlinc}"
JAVA="${2:-java}"
test_output_dir="$(mktemp -d "${TMPDIR:-/tmp}/gamebar-tests.XXXXXX")"
trap 'rm -rf "$test_output_dir"' EXIT
"$KOTLINC" src/com/android/gamebar/CsvCodec.kt src/com/android/gamebar/CsvRecording.kt src/com/android/gamebar/FpsReading.kt src/com/android/gamebar/PresetValues.kt src/com/android/gamebar/ChartTimeline.kt src/com/android/gamebar/LogTime.kt src/com/android/gamebar/SampleStatistics.kt tests/unit/*.kt -d "$test_output_dir/tests.jar"
"$JAVA" -cp "$test_output_dir/tests.jar:${3:-$(dirname "$(command -v "$KOTLINC")")/../lib/kotlin-stdlib.jar}" com.android.gamebar.TestMainKt
