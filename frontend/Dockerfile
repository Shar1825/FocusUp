# ==============================================================================
# Etapa 1: Compilador (JDK 17 + Android SDK + Gradle + Kotlin Multiplatform WASM)
# ==============================================================================
FROM eclipse-temurin:17-jdk AS builder

WORKDIR /app

# Instalación de utilidades del sistema (incluye libatomic1 para Node/Yarn en Linux)
RUN apt-get update && apt-get install -y --no-install-recommends \
    curl unzip git libatomic1 \
    && rm -rf /var/lib/apt/lists/*

# Configuración e Instalación del Android SDK para AGP 9.1.1 / compileSdk 37 / Build Tools 36.0.0
# (la plataforma compileSdk 37 la descarga AGP durante la compilación de Gradle)
ENV ANDROID_HOME=/opt/android-sdk
ENV PATH=${PATH}:${ANDROID_HOME}/cmdline-tools/latest/bin:${ANDROID_HOME}/platform-tools

RUN mkdir -p ${ANDROID_HOME}/cmdline-tools && \
    curl -fsSL https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip -o /tmp/cmdline-tools.zip && \
    unzip -q /tmp/cmdline-tools.zip -d ${ANDROID_HOME}/cmdline-tools && \
    mv ${ANDROID_HOME}/cmdline-tools/cmdline-tools ${ANDROID_HOME}/cmdline-tools/latest && \
    rm /tmp/cmdline-tools.zip && \
    yes | ${ANDROID_HOME}/cmdline-tools/latest/bin/sdkmanager --licenses && \
    ${ANDROID_HOME}/cmdline-tools/latest/bin/sdkmanager "build-tools;36.0.0" "platform-tools"

# Copiar wrapper y archivos de configuración de Gradle
COPY gradlew .
COPY gradle gradle
COPY gradle.properties settings.gradle.kts build.gradle.kts ./
COPY gradle/libs.versions.toml gradle/libs.versions.toml

# Copiar scripts de construcción de módulos
COPY androidApp/build.gradle.kts androidApp/
COPY shared/build.gradle.kts shared/
COPY webApp/build.gradle.kts webApp/

# Otorgar permisos de ejecución a gradlew
RUN chmod +x gradlew

# Copiar el código fuente
COPY shared shared
COPY webApp webApp

# Compilar la distribución de producción WebAssembly (:webApp:wasmJsBrowserDistribution)
RUN ./gradlew :webApp:wasmJsBrowserDistribution --no-daemon

# ==============================================================================
# Etapa 2: Servidor Web Caddy de Producción
# ==============================================================================
FROM caddy:2-alpine

# Copiar la configuración personalizada de Caddy
COPY Caddyfile /etc/caddy/Caddyfile

# Copiar la distribución compilada en la Etapa 1
COPY --from=builder /app/webApp/build/dist/wasmJs/productionExecutable /usr/share/caddy

EXPOSE 8080
