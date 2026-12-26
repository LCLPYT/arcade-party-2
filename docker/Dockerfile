# syntax=docker/dockerfile:1
FROM alpine:3.25.1 AS mrpack-downloader

RUN apk add --no-cache curl

WORKDIR /deps
COPY docker/download_mrpack_install.sh ./
RUN ./download_mrpack_install.sh

# only build for amd64 since artifacts (jar + mods.mrpack) are platform independent
FROM --platform=linux/amd64 eclipse-temurin:25.0.5.1_2-jdk-alpine-3.24 AS builder

ARG packwiz_commit=170b22d785959dda5876b54b7f16e1b807a57fb6

RUN apk add --no-cache --update go && \
    go install github.com/packwiz/packwiz@${packwiz_commit}

WORKDIR /packwiz

COPY docker/packwiz .

## build modpack file
RUN ~/go/bin/packwiz modrinth export -o mods.mrpack

# build project
WORKDIR /project

COPY gradle gradle
COPY gradlew build.gradle gradle.properties settings.gradle LICENSE ./
COPY --parents src/lib/build.gradle.kts src/lib/src/main/resources/ap2-lib.accesswidener ./
COPY --parents src/minigames/*/src/main/resources/*.accesswidener ./
COPY --parents src/modes/*/build.gradle.kts ./
COPY --parents src/minigames/*/build.gradle.kts ./

RUN --mount=type=cache,target=/root/.gradle \
    ./gradlew dependencies --no-daemon > /dev/null

COPY src src

RUN --mount=type=cache,target=/root/.gradle \
    ./gradlew build --no-daemon \
    && rm build/libs/*-sources.jar

# separate stage for runtime image
# glibc-based distro is required for kibu-physics (libbullet links against glibc)
FROM eclipse-temurin:25.0.5.1_2-jre-resolute

# Java needs a UTF-8 locale to access files with non-ASCII names, e.g. songs
ENV LC_ALL=C.UTF-8

RUN apt-get update && apt-get install -y --no-install-recommends \
    rsync \
    && rm -rf /var/lib/apt/lists/*

# user setup (1000:1000)
RUN userdel -r $(getent passwd 1000 | cut -d: -f1) 2>/dev/null || true && \
    groupdel $(getent group 1000 | cut -d: -f1) 2>/dev/null || true && \
    groupadd -g 1000 minecraft && \
    useradd -s /bin/false -u 1000 -g minecraft -d /home/minecraft -m minecraft

COPY --from=mrpack-downloader /deps/mrpack-install /usr/bin/mrpack-install

WORKDIR "/preset"

COPY docker/server.sh .
COPY --from=builder /packwiz/mods.mrpack .

COPY --from=builder /project/src/main/resources/assets/ap2/icon_64px.png server/server-icon.png
COPY --from=builder /project/build/libs/*.jar server/mods/

USER minecraft

WORKDIR "/data"

EXPOSE 25565/tcp
EXPOSE 24454/udp

HEALTHCHECK --interval=30s --timeout=10s --start-period=120s --retries=3 \
  CMD bash -c 'echo > /dev/tcp/localhost/25565' || exit 1

STOPSIGNAL SIGTERM

CMD ["/preset/server.sh"]
