#! /bin/sh

if [ ! -f javabot.properties ]
then
    echo Please create a javabot.properties file to configure your bot.
else
    java -jar quarkus-app/quarkus-run.jar
fi
