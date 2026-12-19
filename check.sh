#!/bin/sh
# Everything CI checks, in Docker. Run it after any change: exercises/ and shared/ affect both apps.
#   1. Exercise Image Engine (512x512 WebP illustrations + catalog.json into exercises/generated/)
#   2. Core JVM tests, JS compilation, Android unit tests + debug APK (in the warm android container)
#   3. Web tests and local web app image (reusing the compiled JS core without building shared/ twice)
#   4. Local web app on http://localhost:8080 restarted, and web/core + web/exercises refreshed
set -e
cd "$(dirname "$0")"
docker compose --profile exercises run --rm --build exercises
docker compose --profile android up -d --build android
docker compose exec -T android ./gradlew \
  :shared:jvmTest \
  :shared:compileProductionExecutableKotlinJs \
  :android:testDebugUnitTest \
  :android:assembleDebug \
  --console=plain
docker buildx bake -f compose.yaml --load \
  --set '*.contexts.core=shared/build/compileSync/js/main/productionExecutable/kotlin' \
  test overfit
docker compose run --rm test
docker compose up -d --no-build overfit
mkdir -p web/core web/exercises
docker cp overfit:/srv/web/core/overfit.mjs web/core/overfit.mjs
cp -r exercises/generated/exercises/. web/exercises/
rm -f web/exercises/catalog.json
echo "All checks passed."
