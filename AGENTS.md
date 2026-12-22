# Javabot

IRC factoid bot with a small admin website. Kotlin on Java 21, Maven, Quarkus (CDI, Qute pages, OIDC login), Morphia
(MongoDB), PircBotX, JUnit.

## Commands

- Compile: `mvn test-compile`. This also reformats the source with Spotless (ktfmt, set up in the
  parent POM), so don't format by hand.
- Test one class: `mvn test -Dtest=LogsOperationTest`
- Test everything: `mvn test`. It can take over 10 minutes; run it in the background.

Tests start their own MongoDB with Testcontainers, so Docker must be running. The local MongoDB in the README is only
for running the bot.

## Issues and pull requests

- File them without a milestone. This repository is exempt from any general rule that requires one.

## Rules

1. Put text the bot says in `src/main/resources/sofia.properties`. The `Sofia` class is generated from it at build time,
   so never edit that class.
2. Don't call library methods added after Java 21. CI builds on Java 21, but a newer local JDK may compile them without
   complaint.

## Known pitfalls

- **Skipped tests look like a pass**: tests that need an API token, such as `WeatherOperationTest`, skip themselves
  without one. If you change that code, check that its tests really ran.
- **Some tests fail without your change**: several call live websites. Run the failing classes on `master` before you
  blame your change or call a failure old.
- **A new operation can be missing without an error**: a `BotOperation` subclass is only found if it has a CDI scope;
  use `@Singleton` like the others. On an existing database it also starts disabled, because only operations listed in
  the saved config run. Enable it with `admin enableOperation --name=<Name>`, where the name is the class name without
  `Operation`.

## More

- [README.md](README.md): setup and running the bot against a live server.
