# Build with the Gradle wrapper on JDK 17: Gradle 9 needs JDK 17 or later. The jar targets Java 11 bytecode.
FROM eclipse-temurin:17-jdk AS builder
WORKDIR /app

# Resolve dependencies on their own first, so this layer stays cached until the build files change.
COPY gradlew settings.gradle.kts build.gradle.kts gradle.properties ./
COPY gradle ./gradle
RUN ./gradlew --no-daemon dependencies > /dev/null

ARG Version=0.0.1
COPY src ./src
RUN ./gradlew --no-daemon buildFatJar -x test -x detekt -PappVersion=${Version}

FROM eclipse-temurin:17-jre

WORKDIR /app

ARG CONTAINER_USER_NAME=dig

# Run as a non-root system user.
RUN groupadd --system ${CONTAINER_USER_NAME} \
    && useradd --system --gid ${CONTAINER_USER_NAME} --no-create-home --shell /usr/sbin/nologin ${CONTAINER_USER_NAME}

COPY --from=builder /app/build/libs/dig-all.jar ./dig-all.jar

EXPOSE 8080

USER ${CONTAINER_USER_NAME}

ENTRYPOINT ["java", "-jar", "dig-all.jar"]
