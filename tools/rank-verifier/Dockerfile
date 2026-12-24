FROM eclipse-temurin:17-jdk AS build
WORKDIR /source
COPY gradlew ./
COPY gradle/ gradle/
COPY core/ core/
RUN ./gradlew --no-daemon -p core installDist

FROM eclipse-temurin:17-jre
WORKDIR /verifier
COPY --from=build /source/core/build/install/notification-cleaner-core/lib/ lib/
USER 65532
ENTRYPOINT ["java", "-cp", "lib/*", "com.graviton94.notificationcleaner.core.RankReplayKt"]
