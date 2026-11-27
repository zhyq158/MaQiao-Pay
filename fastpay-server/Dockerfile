FROM maven:3.9.9-eclipse-temurin-17 AS build
WORKDIR /src
ENV MAVEN_OPTS="-Xmx768m -XX:MaxMetaspaceSize=256m"
COPY pom.xml .
COPY src ./src
RUN mvn -B -DskipTests package

FROM eclipse-temurin:17-jre-jammy
RUN groupadd --system fastpay && useradd --system --gid fastpay --home-dir /app fastpay
WORKDIR /app
COPY --from=build /src/target/fastpay-server-1.0.0.jar /app/fastpay.jar
USER fastpay
EXPOSE 7001
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=70.0", "-jar", "/app/fastpay.jar", "--spring.profiles.active=prod"]
