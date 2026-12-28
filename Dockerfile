# Pré-requisito: rodar `mvn package` no host antes (gera target/sistema-pedidos-0.0.1-SNAPSHOT.jar).
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY target/sistema-pedidos-0.0.1-SNAPSHOT.jar app.jar
# Banco H2 em ./dados (relativo a /app), montado como volume pelo compose.
VOLUME /app/dados
EXPOSE 8082
ENTRYPOINT ["java", "-jar", "app.jar"]
