# Javabot

IRC factoid bot with a small admin website. Kotlin on Java 17, Maven, Guice, Morphia (MongoDB), PircBotX, Dropwizard,
TestNG.

## Commands

- Compile: `mvn test-compile`. This also reformats the source with Spotless (ktfmt, set up in the
  parent POM), so don't format by hand.
- Test one class: `mvn test -Dtest=LogsOperationTest`
- Test everything: `mvn test -Dtest='!WeatherOperationTest'`. It can take over 10 minutes; run it in the background.

Tests start their own MongoDB with Testcontainers, so Docker must be running. The local MongoDB in the README is only
for running the bot.

## Issues and pull requests

- File them without a milestone. This repository is exempt from any general rule that requires one.

## Rules

1. Put text the bot says in `src/main/resources/sofia.properties`. The `Sofia` class is generated from it at build time,
   so never edit that class.
2. Don't call Java 21 library methods. CI builds on Java 17, but a newer local JDK may compile them without complaint.

## Known pitfalls

- **Skipped tests look like a pass**: without an OpenWeatherMap token, `WeatherOperationTest` makes TestNG skip the
  whole suite, and the build still succeeds. Exclude that class as above, and check the skipped count before trusting a
  green build, CI included.
- **Some tests fail without your change**: several call live websites. Run the failing classes on `master` before you
  blame your change or call a failure old.
- **New operations start disabled on an existing database**: `BotOperation` subclasses are found by reflection, but only
  those listed in the saved config run. Enable one with `admin enableOperation --name=<Name>`, where the name is the
  class name without `Operation`.

## More

- [README.md](README.md): setup and running the bot against a live server.
