# 通用 Rust 编译镜像：编译 IOT_Power（Linux、Windows、Android arm64）与 Cross-SystemConnect（Linux、Windows）。
# 自包含：直接基于官方 rust 镜像，本机与 GitHub Actions 用同一份 Dockerfile 构建，不再依赖本机私有的基础镜像。
# 源码在运行时挂载到 /src，镜像里不放源码。
#   本机：   bash scripts/docker-build.sh --image
#   GitHub： .github/workflows/ci.yml 构建并推送到 ghcr.io/hadyliu/iot-power-builder
FROM rust:1-bookworm

RUN apt-get update && apt-get install -y --no-install-recommends \
        build-essential pkg-config zip curl unzip openjdk-17-jdk-headless \
        gcc-mingw-w64-x86-64 \
        libudev-dev libusb-1.0-0-dev \
        libxkbcommon-dev libwayland-dev libgl1-mesa-dev \
        nsis \
        libwebkit2gtk-4.1-dev libgtk-3-dev \
        libx11-dev libxi-dev libxtst-dev libxfixes-dev libxrandr-dev \
        libxdo-dev libayatana-appindicator3-dev \
    && rm -rf /var/lib/apt/lists/* \
    && rustup target add x86_64-pc-windows-gnu aarch64-linux-android \
    && rustup component add clippy rustfmt \
    && cargo install cargo-deb --locked --root /usr/local/cargo \
    && cargo install cargo-ndk --locked --root /usr/local/cargo \
    && rm -rf /usr/local/cargo/registry /usr/local/cargo/git

ARG ANDROID_CMDLINE_TOOLS_REVISION=11076708
ARG ANDROID_NDK_VERSION=27.2.12479018
ARG ANDROID_NDK_ARCHIVE_SHA1=090e8083a715fdb1a3e402d0763c388abb03fb4e
ARG ANDROID_NDK_ARCHIVE_SIZE=663987688
ARG ANDROID_NDK_CHUNK_SIZE=16777216
ARG ANDROID_PLATFORM=35
ARG ANDROID_BUILD_TOOLS=35.0.0
ARG GRADLE_VERSION=8.9
ARG GRADLE_SHA256=d725d707bfabd4dfdc958c624003b3c80accc03f7037b5122c4b1d0ef15cecab

ENV ANDROID_SDK_ROOT=/opt/android-sdk \
    ANDROID_HOME=/opt/android-sdk \
    ANDROID_NDK_HOME=/opt/android-sdk/ndk/${ANDROID_NDK_VERSION} \
    ANDROID_NDK_ROOT=/opt/android-sdk/ndk/${ANDROID_NDK_VERSION} \
    PATH=/opt/android-sdk/cmdline-tools/latest/bin:/opt/android-sdk/platform-tools:/opt/gradle/gradle-${GRADLE_VERSION}/bin:$PATH

RUN set -eu; \
    mkdir -p "$ANDROID_SDK_ROOT/cmdline-tools"; \
    curl -fsSL --http1.1 --retry 5 --retry-all-errors --retry-delay 2 --continue-at - \
        "https://dl.google.com/android/repository/commandlinetools-linux-${ANDROID_CMDLINE_TOOLS_REVISION}_latest.zip" \
        -o /tmp/android-cmdline-tools.zip; \
    unzip -q /tmp/android-cmdline-tools.zip -d "$ANDROID_SDK_ROOT/cmdline-tools"; \
    mv "$ANDROID_SDK_ROOT/cmdline-tools/cmdline-tools" "$ANDROID_SDK_ROOT/cmdline-tools/latest"; \
    yes | sdkmanager --licenses >/dev/null; \
    for attempt in 1 2 3 4 5; do \
        if sdkmanager --install \
            "platforms;android-${ANDROID_PLATFORM}" \
            "build-tools;${ANDROID_BUILD_TOOLS}"; then break; fi; \
        if [ "$attempt" -eq 5 ]; then echo "Android SDK package installation failed after 5 attempts" >&2; exit 1; fi; \
        echo "Android SDK package download failed; retrying ($attempt/5)" >&2; \
        rm -rf "$ANDROID_SDK_ROOT/.temp" /root/.android/cache; \
        sleep 5; \
    done; \
    : > /tmp/android-ndk.zip; \
    start=0; \
    while [ "$start" -lt "$ANDROID_NDK_ARCHIVE_SIZE" ]; do \
        end=$((start + ANDROID_NDK_CHUNK_SIZE - 1)); \
        if [ "$end" -ge "$ANDROID_NDK_ARCHIVE_SIZE" ]; then end=$((ANDROID_NDK_ARCHIVE_SIZE - 1)); fi; \
        rm -f /tmp/android-ndk.part; \
        curl -fsSL --http1.1 --retry 5 --retry-all-errors --retry-delay 2 \
            --range "$start-$end" \
            https://dl.google.com/android/repository/android-ndk-r27c-linux.zip \
            -o /tmp/android-ndk.part; \
        expected=$((end - start + 1)); \
        actual=$(wc -c < /tmp/android-ndk.part); \
        if [ "$actual" -ne "$expected" ]; then \
            echo "Invalid NDK range $start-$end: expected $expected bytes, received $actual" >&2; \
            exit 1; \
        fi; \
        cat /tmp/android-ndk.part >> /tmp/android-ndk.zip; \
        start=$((end + 1)); \
    done; \
    echo "${ANDROID_NDK_ARCHIVE_SHA1}  /tmp/android-ndk.zip" | sha1sum --check --status -; \
    mkdir -p "$(dirname "$ANDROID_NDK_HOME")"; \
    unzip -q /tmp/android-ndk.zip -d /tmp; \
    mv /tmp/android-ndk-r27c "$ANDROID_NDK_HOME"; \
    curl -fsSL --http1.1 --retry 5 --retry-all-errors --retry-delay 2 --continue-at - \
        "https://services.gradle.org/distributions/gradle-${GRADLE_VERSION}-bin.zip" \
        -o /tmp/gradle.zip; \
    echo "${GRADLE_SHA256}  /tmp/gradle.zip" | sha256sum --check --status -; \
    mkdir -p /opt/gradle; \
    unzip -q /tmp/gradle.zip -d /opt/gradle; \
    rm -f /tmp/android-cmdline-tools.zip /tmp/android-ndk.zip /tmp/gradle.zip; \
    rm -rf "$ANDROID_SDK_ROOT/.temp" /root/.android/cache

ENV CARGO_TARGET_X86_64_PC_WINDOWS_GNU_LINKER=x86_64-w64-mingw32-gcc \
    CC_x86_64_pc_windows_gnu=x86_64-w64-mingw32-gcc \
    AR_x86_64_pc_windows_gnu=x86_64-w64-mingw32-ar \
    WINDRES=x86_64-w64-mingw32-windres

WORKDIR /src
CMD ["bash"]
