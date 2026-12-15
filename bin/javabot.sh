#! /bin/sh

git pull --rebase
mvn generate-resources
mvn package -DskipTests
java -jar target/quarkus-app/quarkus-run.jar
