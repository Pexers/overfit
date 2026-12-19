# Standalone Exercise Image Engine: turns declarative JSON files in exercises/definitions/
# into standardized 512x512 WebP anatomical illustrations + catalog.json.
FROM node:26-alpine
RUN apk add --no-cache rsvg-convert libwebp-tools
WORKDIR /engine
COPY engine/ ./
ENTRYPOINT ["node", "/engine/generate.mjs"]
