# ADR-005: Add kotlin-test and kotlin-test-junit to the :shared module

Status: accepted
Date: 2026-10-13
Goal: G1-parser (feature F1, `PROJECT.md` §6)

## Context

The parser in `shared/src/main/kotlin/com/mapscoms/shared/parser/TransitDataParser.kt`
must be unit-testable, and `AGENTS.md` §7 gate G3 requires unit tests to run.
`./gradlew :shared:test` existed but had no test sources, so it reported
`NO-SOURCE` and never ran a Kotlin assertion.

`kotlin-test` is a third-party package (JetBrains, same version as the Kotlin
compiler 2.1.0), and `AGENTS.md` §10 forbids adding a dependency without an ADR.

Facts found while wiring the module:

- The Gradle distribution is Gradle 8.9
  (`gradle/wrapper/gradle-wrapper.properties:4`
  `distributionUrl=...gradle-8.9-bin.zip`). Its `lib/` contains only
  `junit-4.13.2.jar`, so the JVM test framework for `:shared` is JUnit 4, not
  JUnit 5.
- Kotlin Gradle Plugin 2.1 does not add `kotlin-test` to the test compile
  classpath by itself. Without the dependency, `import kotlin.test.assertEquals`
  failed with `Unresolved reference 'test'`.
- `kotlin-test-annotations-common` is filtered out by the Kotlin Gradle Plugin
  (`excludeStdlibAndKotlinTestCommonFromPlatformCompilations`), so the `@Test`
  annotation is unavailable in this module.
- A top-level Kotlin function named `testProbe` is not collected by JUnit 4
  (file-level functions compile to static methods), which produced a false green
  run with no test output.

## Decision

Add two entries to `gradle/libs.versions.toml`
(`kotlin-test = "2.1.0"`, `kotlin-test-junit = "2.1.0"`) and add them as
`implementation(libs.kotlin.test)` and `implementation(libs.kotlin.test.junit)`
to the `dependencies` block of `shared/build.gradle.kts`.

Test classes extend the JUnit 4 base class and name each test method `test*`:

```kotlin
import kotlin.test.assertEquals
import junit.framework.TestCase

class TransitDataParserTest : junit.framework.TestCase() {
    fun testEnglishNotificationWithAllFields() { ... }
}
```

`kotlin-test-junit` registers `META-INF/services/kotlin.test.AsserterContributor`
(`JUnitAsserter`), so `kotlin.test` assertions report through JUnit 4.

## Consequences

Positive:
- `./gradlew :shared:test` runs real Kotlin assertions and fails the build on a
  failing assert (verified: `ProbeTest > testProbe FAILED`,
  `junit.framework.AssertionFailedError at ProbeTest.kt:8`).
- Assertions stay in the `kotlin.test` API, so the same test bodies work
  unchanged if the module later moves to a JUnit 5 or Kotlin-native runner.

Negative:
- The test shape is JUnit 4 specific: the supertype must be written with
  parentheses (`junit.framework.TestCase()`) and method names must start with
  `test`. A future Gradle upgrade that ships JUnit 5 changes the base class.
- Gradle prints no test output when the suite passes. Verification must read
  `shared/build/test-results/test/TEST-com.mapscoms.shared.parser.TransitDataParserTest.xml`
  and check `failures="0" errors="0"`.
- `:shared` now pulls two extra jars into its compile classpath. They are test-only
  and do not ship in `:app` or `:wear` artifacts.

## Alternatives rejected

- Use `junit-jupiter` (JUnit 5, already in the catalog for `:app`): Gradle 8.9
  has no JUnit 5 runner in its distribution, so the task would not run.
- Use `@Test` from `kotlin.test`: the annotations package is filtered by the
  Kotlin Gradle Plugin, and `@Test("name")` resolves to an annotation that takes
  `KClass<out Throwable>` arguments, not a name.
- Put the parser tests in `:app` instead of `:shared`: rejected because the
  parser lives in `:shared` and `:app` tests would not cover the `:shared`
  compile target.
