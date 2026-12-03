FROM eclipse-temurin:17-jdk AS build
WORKDIR /app
COPY java java
RUN javac --release 17 -d classes java/desk/*.java
FROM eclipse-temurin:17-jre
WORKDIR /app
ADD https://repo.maven.apache.org/maven2/org/xerial/sqlite-jdbc/3.46.1.3/sqlite-jdbc-3.46.1.3.jar /app/lib/sqlite.jar
ADD https://repo.maven.apache.org/maven2/org/slf4j/slf4j-api/2.0.16/slf4j-api-2.0.16.jar /app/lib/slf4j.jar
COPY --from=build /app/classes classes
ENTRYPOINT ["java","-cp","classes:lib/*"]
