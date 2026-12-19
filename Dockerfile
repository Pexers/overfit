# Exercise Image Engine stage: generates 512x512 WebP illustrations + catalog.json from exercises/definitions/.
FROM node:26-alpine AS exercises
RUN apk add --no-cache rsvg-convert libwebp-tools
WORKDIR /engine
COPY exercises/engine ./
COPY exercises/definitions ./definitions
RUN node /engine/generate.mjs /engine/definitions /out

# Shared Kotlin Multiplatform core: JVM tests + Kotlin/JS compilation.
FROM eclipse-temurin:27-jdk AS core
WORKDIR /src
COPY --chmod=755 gradlew ./
COPY gradle ./gradle
COPY settings.gradle build.gradle gradle.properties ./
COPY exercises/definitions ./exercises/definitions
COPY shared ./shared
COPY fixtures ./fixtures
RUN --mount=type=cache,target=/root/.gradle \
    --mount=type=cache,target=/src/.gradle,sharing=locked \
    --mount=type=cache,target=/src/shared/build,sharing=locked \
    ./gradlew --no-daemon -q :shared:jvmTest :shared:compileProductionExecutableKotlinJs \
 && cp /src/shared/build/compileSync/js/main/productionExecutable/kotlin/overfit-shared.mjs /overfit-shared.mjs

FROM node:26-alpine AS esbuild-bin
WORKDIR /build
RUN npm install --no-save --no-audit --no-fund esbuild@0.28.2

FROM esbuild-bin AS core-js
COPY --from=core /overfit-shared.mjs ./
RUN npx esbuild overfit-shared.mjs --minify --format=esm --target=es2020 --legal-comments=none --outfile=/out/overfit.mjs

FROM esbuild-bin AS web-min
COPY web /web-src
RUN mkdir -p /web-out/lib \
 && npx esbuild /web-src/app.js --minify --format=esm --target=es2020 --legal-comments=none --outfile=/web-out/app.js \
 && npx esbuild /web-src/styles.css --minify --legal-comments=none --outfile=/web-out/styles.css \
 && for f in /web-src/lib/*.js; do \
      npx esbuild "$f" --minify --format=esm --target=es2020 --legal-comments=none --outfile="/web-out/lib/$(basename "$f")"; \
    done

FROM scratch AS core-out
COPY --from=core-js /out/overfit.mjs /

# Static site (identical to what GitHub Pages serves): minified web/, compiled core, and 512x512 WebP exercise images.
FROM scratch AS site
COPY web /
COPY --from=web-min /web-out /
COPY --from=core-js /out/overfit.mjs /core/overfit.mjs
COPY --from=exercises /out/exercises /exercises

# Web & core-JS tests against shared fixtures.
FROM node:26-alpine AS test
WORKDIR /app
COPY package.json ./
COPY --from=site / ./web
COPY exercises/definitions ./exercises/definitions
COPY exercises/engine ./exercises/engine
COPY fixtures ./fixtures
COPY test ./test
USER node
CMD ["node", "--test", "test/*.test.js"]

# Serves the site just like GitHub Pages: static files only.
FROM nginx:1.31-alpine AS app
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=site / /srv/web
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=5s --start-period=5s \
  CMD wget -qO- http://127.0.0.1:8080/ >/dev/null || exit 1
