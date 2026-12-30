FROM node:22-alpine AS ui
WORKDIR /ui
COPY Frontend/package*.json ./
RUN npm ci
COPY Frontend/ .
RUN npm run build

FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /project/Backend
COPY Backend/ .
COPY --from=ui /ui/dist ../Frontend/dist
RUN mvn -B package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /project/Backend/target/fieldcart-1.jar app.jar
ENTRYPOINT ["java","-Xmx256m","-jar","app.jar"]
