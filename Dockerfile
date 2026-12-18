FROM maven:3.9-eclipse-temurin-21 AS build
LABEL authors="sergey_shcherbkov"
WORKDIR /app
COPY pom.xml .
COPY common/pom.xml common/
COPY common/src common/src
COPY matcher/pom.xml matcher/
COPY matcher/src matcher/src
COPY parser/pom.xml parser/
COPY web/pom.xml web/
COPY web/src web/src
RUN --mount=type=cache,target=/root/.m2 mvn -pl web -am clean package -DskipTests


FROM eclipse-temurin:21-jre AS run
WORKDIR /app
# /app принадлежит root: журналу правок врача нужна своя папка, доступная пользователю app (том — в docker-compose)
RUN useradd -r app && mkdir data && chown app data
COPY --from=build /app/web/target/web-*.jar app.jar
COPY resources/acts/DB_FILE ./resources/acts/
ENV DB_FILE_PATH=/app/resources/acts/DB_FILE
ENV CIM10_CORRECTIONS_PATH=/app/data/corrections-cim10.tsv
EXPOSE 7070

USER app
ENTRYPOINT ["java", "-jar", "app.jar"]
