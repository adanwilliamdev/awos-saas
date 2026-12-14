FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
# O Maven Central limita requisições por IP (429) em redes compartilhadas, como os runners de CI.
# Tenta de novo com espera crescente; o que já foi baixado fica em ~/.m2, então cada tentativa avança.
RUN n=0; until mvn -B dependency:go-offline; do \
      n=$((n+1)); [ "$n" -ge 5 ] && exit 1; echo "Maven falhou, tentativa $n/5"; sleep $((n*20)); \
    done
COPY src ./src
RUN n=0; until mvn -B clean package -DskipTests; do \
      n=$((n+1)); [ "$n" -ge 5 ] && exit 1; echo "Maven falhou, tentativa $n/5"; sleep $((n*20)); \
    done

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

# Não roda como root: um comprometimento da aplicação não vira controle do container.
RUN addgroup -S app && adduser -S app -G app
COPY --from=build --chown=app:app /app/target/*.jar app.jar
USER app

# Dimensiona o heap pelo limite de memória do container (não pelo da máquina).
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75"

EXPOSE 8080

# /actuator/health é público; o wget do busybox retorna erro se o status não for 2xx.
HEALTHCHECK --interval=15s --timeout=3s --start-period=45s --retries=5 \
  CMD wget -q -O /dev/null http://localhost:8080/actuator/health || exit 1

ENTRYPOINT ["java", "-jar", "app.jar"]
