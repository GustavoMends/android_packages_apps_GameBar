#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
KOTLINC="${1:-kotlinc}"
JAVA="${2:-java}"
test_output_dir="$(mktemp -d "${TMPDIR:-/tmp}/gamebar-tests.XXXXXX")"
trap 'rm -rf "$test_output_dir"' EXIT
sources=()
for name in CsvCodec CsvRecording FpsReading TemperatureUnits ProcessOwnership PresetValues ChartTimeline SamplingSchedule LogTime SampleStatistics PerAppLogReader; do
    path="src/com/android/gamebar/$name.kt"
    if [ -f "$path" ]; then sources+=("$path"); fi
done
sources+=(src/com/android/gamebar/ui/components/PickerColors.kt)
mapfile -t stub_sources < <(rg --files tests/stubs -g '*.kt')
if [ -f tests/stubs/android/content/Context.kt ]; then
    sources+=(src/com/android/gamebar/GameBarFpsMeter.kt src/com/android/gamebar/GameBarMemInfo.kt)
fi
"$KOTLINC" "${sources[@]}" "${stub_sources[@]}" tests/unit/*.kt -d "$test_output_dir/tests.jar"
"$JAVA" -cp "$test_output_dir/tests.jar:${3:-$(dirname "$(command -v "$KOTLINC")")/../lib/kotlin-stdlib.jar}" com.android.gamebar.TestMainKt
if [ -n "${4:-}" ] && [ -f tests/parse/ParseKotlin.kt ]; then
    "$KOTLINC" tests/parse/ParseKotlin.kt -classpath "$4:$3" -d "$test_output_dir/parser.jar"
    "$JAVA" -cp "$test_output_dir/parser.jar:$(dirname "$4")/*" ParseKotlinKt "$PWD/src"
fi
