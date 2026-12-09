#!/usr/bin/env bash
# Практична №25: автоматичний запуск тестів і генерація звітів.
#   ./run-tests.sh            — юніт-, інтеграційні та UI-тести (Robolectric) + звіт покриття
#   ./run-tests.sh --device   — додатково інструментальні тести на підключеному пристрої/емуляторі
set -euo pipefail
cd "$(dirname "$0")"
./gradlew --continue :app:createDemoDebugUnitTestCoverageReport
echo "Звіт тестів:    app/build/reports/tests/testDemoDebugUnitTest/index.html"
echo "Звіт покриття:  app/build/reports/coverage/test/demo/debug/index.html"
if [[ "${1:-}" == "--device" ]]; then
  ./gradlew :app:connectedDemoDebugAndroidTest
  echo "Інструментальні: app/build/reports/androidTests/connected/debug/flavors/demo/index.html"
fi
