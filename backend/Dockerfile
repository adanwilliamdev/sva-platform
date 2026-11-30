# syntax=docker/dockerfile:1
# ---- build: compila e empacota o jar (dependências em cache) ----
FROM maven:3.9-eclipse-temurin-21 AS builder
WORKDIR /build
COPY pom.xml ./
RUN mvn -B -q dependency:go-offline
COPY src ./src
RUN mvn -B -q package -DskipTests

# ---- runtime: só o JRE + o jar ----
FROM eclipse-temurin:21-jre-alpine
RUN adduser -D -u 1000 app && mkdir -p /app/uploads && chown -R app:app /app
WORKDIR /app
COPY --from=builder /build/target/sva-api.jar app.jar
USER app
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75"
EXPOSE 8000
HEALTHCHECK --interval=15s --timeout=5s --start-period=40s --retries=5 \
  CMD wget -qO- http://127.0.0.1:8000/health >/dev/null || exit 1
# FORWARD_HEADERS_STRATEGY=native atrás de proxy reverso, para o rate limit enxergar o IP real.
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
