FROM eclipse-temurin:21-jdk AS build
WORKDIR /build
COPY src ./src
RUN javac -d classes $(find src -name '*.java') \
 && jar --create --file app.jar --main-class dev.tfcourse.App -C classes .

FROM eclipse-temurin:21-jre
WORKDIR /app

ADD https://repo1.maven.org/maven2/org/postgresql/postgresql/42.7.4/postgresql-42.7.4.jar lib/postgresql.jar
COPY --from=build /build/app.jar app.jar

ARG APP_VERSION=dev
ENV APP_VERSION=${APP_VERSION}

EXPOSE 8080
ENTRYPOINT ["java", "-cp", "app.jar:lib/*", "dev.tfcourse.App"]
