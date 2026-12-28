FROM ghcr.io/graalvm/native-image-community:25 AS build

WORKDIR /workspace

COPY gradlew build.gradle settings.gradle ./
COPY gradle/ gradle/
RUN ./gradlew --no-daemon --version

COPY checkstyle/ checkstyle/
COPY src/ src/

RUN --mount=type=cache,target=/root/.gradle \
    ./gradlew --no-daemon nativeCompile

FROM node:24-bookworm-slim AS ocr

RUN npm install --prefix /opt/liteparse @llamaindex/liteparse@2.26.0

FROM debian:bookworm-slim

RUN apt-get update && apt-get install -y --no-install-recommends ca-certificates zlib1g \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --gid 65532 nonroot \
    && useradd --uid 65532 --gid 65532 --create-home nonroot

COPY --from=ocr /usr/local/bin/node /usr/local/bin/node
COPY --from=ocr /opt/liteparse /opt/liteparse

WORKDIR /app

COPY --from=build /workspace/build/native/nativeCompile/application ./application

ENV SPRING_PROFILES_ACTIVE=prod
ENV OCR_COMMAND=/opt/liteparse/node_modules/.bin/lit

EXPOSE 8080

USER 65532:65532

RUN $OCR_COMMAND models pull ocria-nano

ENTRYPOINT ["/app/application"]
