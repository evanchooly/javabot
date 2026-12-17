# Javabot — Improvement & Cleanup Checklist

Findings from a repo-wide review (2026-08-20), checked again on 2026-12-15 against
master (`fb3134bd`), after the move to Quarkus. Kotlin/Quarkus/Morphia IRC bot,
Maven build.

## Repository hygiene
- [x] Untracked working-tree clutter should be committed, gitignored, or removed:
      `mvn.out` (build log), `pom.xml.exclusions` (looks like a stale backup pom —
      older parent v34 vs current v69, javax vs jakarta swapped), `quarkus/` and
      `.quarkus/` (appear to be unrelated Quarkus scaffolding, not part of this
      project), `bin/dldump.sh`, `bin/importDumps.sh`.
- [ ] `lib/pircbotx-2.3-SNAPSHOT.jar` is a binary jar committed to git for a
      `system`-scoped Maven dependency on a `2.3-SNAPSHOT` build — no source,
      no provenance, can't be audited or rebuilt, and Maven `system` scope is
      deprecated/discouraged. Maven Central stops at 2.1, so there is no
      release to switch to. Publish this to a repo (even a local/GitHub
      Packages one) or vendor the actual source.
- [ ] `downloads/` holds large javadoc/library jars (guava, jakarta EE, morphia —
      ~27MB total) fetched manually per the README; confirm these are meant to
      stay out of git (they're gitignored) but consider scripting the download
      instead of manual copy-paste steps.
- [x] README still references Travis CI badge/build (`travis-ci.org`), but CI
      has moved to GitHub Actions (`.github/workflows/*`) — badge is stale/dead.
- [ ] README build/setup instructions are manual and multi-step (install mongo,
      manually download JDK javadoc zip, copy sample properties) — a setup
      script or `docker-compose` based dev flow would reduce onboarding friction.
- [ ] README and `javabot-sample.yml` still describe the Dropwizard website:
      `javabot.yml` is no longer read, the port is 8080 rather than 8081, and the
      login settings are now environment variables (see
      `javabot-sample.properties`). Delete the sample file, update the README,
      and remove the `javabot.yml` check in `Javabot.startWebApp()`. Also check
      that `mvn exec:java` still starts the bot under Quarkus.

## Dependencies — outdated / abandoned libraries
- [ ] `org.twitter4j:twitter4j-core:4.1.2` — Twitter API v1.1 support is
      largely dead since X/Twitter's API changes, and `TwitterService.kt` still
      calls it (`v1()`). It only runs when all four Twitter keys are set; verify
      that it still works, or drop the feature.
- [ ] `com.rosaloves:bitlyj:2.0.0` — confirmed dead: nothing imports it, and
      `net.thauvin.erik:bitly-shorten` does the work. Remove it.
- [ ] `net.htmlparser.jericho:jericho-html:3.4` — unmaintained since ~2015 and
      now only used by the web view tests. Give it `test` scope, or move those
      tests to `jsoup` and remove it.
- [x] `org.brickred:socialauth` / `socialauth-filter` — removed in #708; login
      now uses Quarkus OIDC.
- [ ] `ca.grimoire.maven:maven-utils:2.0` — confirmed unused. Remove it.
- [ ] `commons-collections:commons-collections:3.2.2` — the legacy artifact.
      Nothing in the source imports it. Remove it.
- [x] `org.reflections:reflections` — removed in #708; operations are now found
      through CDI.
- [ ] `org.pircbotx:pircbotx:2.3-SNAPSHOT` — depending on an unreleased
      SNAPSHOT of the core IRC library long-term is risky. The jar in `lib/`
      (see Repository hygiene) makes builds repeatable but not auditable: pin it
      to a known commit with the source available.
- [ ] More dependencies that nothing in the source uses: `zt-exec`,
      `google-api-services-youtube`, `kotlinx-coroutines-core`,
      `maven-javadoc-plugin`, `asm-tree`, `logback-access`, `jaxb-api`,
      `activation`, `xz` and the two `selenium` drivers. Remove them one at a
      time and start the bot after each, in case a library needs one at runtime.

## Build / project structure
- [x] `pom.xml` disables the `default-compile`/`default-testCompile` Maven
      lifecycle bindings in favor of custom `java-compile`/`java-test-compile`
      IDs bound to the same phases — but there is no `src/main/java`, this is
      a pure-Kotlin project (`src/main/kotlin`, `src/test/kotlin`). Worth
      double-checking whether this compiler-plugin config is legacy cruft
      left over from a Java→Kotlin migration. Removing it dropped the
      project to the parent's default `kotlin.compiler.jvmTarget` (11) since
      there's no `src/main/java` for a Java-side `<release>` to matter —
      fixed by setting `kotlin.compiler.jvmTarget` to 17 explicitly.
- [x] `pom.xml.exclusions` (untracked) suggests an in-progress or abandoned
      experiment reverting `javax.xml.bind`/`javax.activation` back from
      `jakarta.*`, and downgrading kotlin/morphia/jackson versions — if this
      was a deliberate rollback branch, it should be a git branch, not a
      loose file in the working tree.
- [ ] No `Dockerfile`/container build for the bot itself, only
      `docker-compose-test.yml` for MongoDB in tests — if deployment is
      manual (`mvn exec:java` on a server), containerizing the bot would
      simplify ops.

## Framework migration — Dropwizard → Quarkus
- [x] Done in #708: the website runs on Quarkus with Qute pages and OIDC login,
      Guice is replaced by CDI, and the tests run under `@QuarkusTest`. The
      FreeMarker leftovers went in #759. The older `quarkus` branch and the
      Copilot Quarkus and Ktor branches are deleted.
- [ ] Not tried yet on the new version: a real Google login, a live IRC
      connection, and a copy of the production database.

## IRC event handling
- [ ] `IrcAdapter.kt` event handling is inconsistent and swallows failures:
      `onMessage`/`onPrivateMessage` (lines 53-92) offload to `bot.executors`
      (a bounded `ThreadPoolExecutor`, queue capacity 50, default
      `AbortPolicy`), but every other handler — `onJoin`, `onPart`, `onQuit`,
      `onKick`, `onAction`, `onNickChange`, `onNotice` — runs synchronously on
      PircBotX's listener-manager thread, most of them doing DB writes inline, so
      a slow write there stalls IRC dispatch for the whole bot.
      `executors.execute` has no try/catch, so a full queue throws
      `RejectedExecutionException` straight back into PircBotX's dispatch thread.
      Exceptions inside `processMessage` itself (as opposed to individual
      operation dispatch in `Javabot.getResponses`, which is caught and logged)
      aren't caught by the bot either. `isChannel` (lines 218-227) also catches
      `Throwable` and does `e.printStackTrace()` instead of using `LOG` like the
      rest of the class, and so does `Javabot.connect()`. Route all handlers
      through the executor uniformly (or make synchronous handling deliberate and
      documented), wrap handler bodies in try/catch with `LOG.error`, and replace
      the stray `printStackTrace()` calls. The `onNotice` NickServ parser (lines
      145-160) is also hand-rolled state accumulated into a shared `ArrayList`
      keyed off literal string matches (`"*** End of Info ***"`,
      `"Information on "`) — worth extracting into a small, separately
      tested parser.
- [ ] The abstraction meant to isolate javabot from PircBotX was never
      finished: `IrcAdapter` uses `org.pircbotx.*` types directly, and only
      `OfflineAdapter.kt` and `IrcBotProducer.kt` import them besides it.
      `OfflineAdapter` subclasses `IrcAdapter` just to override `action`/
      `joinChannel`/`leave`/`isOnCommonChannel`/etc., and its only user is the
      test class `MockIrcAdapter`. It also needs a `@Typed` workaround to keep
      CDI from confusing it with the real adapter. Remove the seam instead of
      completing it: move what the tests need from `OfflineAdapter` into
      `MockIrcAdapter` and delete `OfflineAdapter`. Keep the `toJavabot()`/
      `toIrcUser()`/`toIrcChannel()` conversion helpers at the bottom of
      `IrcAdapter.kt` — that model-conversion layer works and is unrelated to the
      seam being removed.

## Code
- [ ] Unhandled `TODO()` calls that throw `NotImplementedError` at runtime:
      `JavadocClassVisitor.kt:132` (`JAVA6 -> TODO()`) and `:240`
      (`else -> TODO("... not mapped")`). The first is reachable:
      `JavadocType.kt:27` picks `JAVA6` for docs built with JDK 1.6, so loading
      such an API fails. It is also an `Error`, not an `Exception`, so
      `Javabot.submitEvent` doesn't catch it and the event is never marked as
      failed.
- [ ] Open TODOs: `KarmaOperation.kt:70` (the "tell" case is already handled a few
      lines above, so the comment can probably go) and `TimezonesUS.kt:3` (moot:
      nothing uses `operations/time/`, so delete the package). The old
      `AdminResource` TODO is gone; an unknown channel now shows the home page.
- [ ] SpotBugs runs in CI (`-Dcode-audits`) but checks nothing here: the parent
      POM limits it to `com.github.spotbugs.spotbugs.*`
      (`antwerkz-parent` 73, `onlyAnalyze`). Set it to `javabot.*`, or turn it
      off. `config/findbugs-exclude.xml` is downloaded from the parent project,
      so change it there.

## CI / testing
- [ ] `upgrades.yml` runs OpenRewrite against a `3.0.0-SNAPSHOT` of
      `dev.morphia.morphia:morphia-rewrite` weekly. The last 30 runs all
      failed. In the latest (2026-12-13), the recipe left a call to
      `autoImportModels`, which Morphia 3 doesn't have. That call is now in
      `DomainProducers.kt`. Fix the recipe, or disable the job until Morphia 3 is
      ready.
- [x] No visible dedicated "tests pass" gate — checked: the shared workflows run
      `mvn install` with the tests, and since #708 the tests really run (before
      that, CI skipped all of them). Coverage is not enforced; see below.
- [ ] `jacoco.version` is a dead property: neither this `pom.xml` nor the parent
      configures `jacoco-maven-plugin`. Remove it, or add coverage reporting.
      `critter.version` is unused too.

## Security / secrets
- [x] `javabot-sample.properties` only has empty placeholders for secrets, and
      `javabot.properties` is gitignored. Config files in git history were
      searched by name on 2026-12-15; no secret scanner was run.
- [x] OAuth flow (`PublicOAuthResource.kt`) relied on the unmaintained
      `socialauth` library — both removed in #708. Quarkus OIDC now handles the
      redirect, state check and session.
