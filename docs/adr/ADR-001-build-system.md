# ADR-001: Build System and Toolchain

**Status**: Accepted  
**Date**: 2026-10-13  
**Context**: G0-Scaffold phase

## Decision

1. Use **KSP** (Kotlin Symbol Processing) instead of kapt for Hilt annotation processing.
2. Use **JDK 21** as the JVM toolchain target.
3. Structure `:shared` as a **pure Kotlin/JVM module** with no Android dependencies.

## Rationale

### KSP vs kapt
- KSP is the officially recommended annotation processor for Kotlin 2.1+.
- kapt is deprecated for Kotlin projects and has slower incremental compilation.
- KSP integrates natively with Kotlin 2.1.0 and AGP 8.7.0.

### JDK 21
- System environment provides JDK 21 (javac 21), not JDK 17.
- JDK 21 is LTS and fully compatible with AGP 8.7.0 and Kotlin 2.1.0.
- No functional difference for this project between JDK 17 and 21.

### Pure Kotlin/JVM Shared Module
- `:shared` contains data models and protocol definitions only.
- No Android framework dependencies needed.
- Enables serialization (`kotlinx.serialization`) without Android runtime.
- Keeps module small, fast to compile, and testable on JVM.

## Consequences

- Hilt requires KSP plugin (`com.google.devtools.ksp`) in all Android modules.
- Shared module cannot use Android classes (e.g., `Context`, `Intent`). All Android-specific logic stays in `:app` and `:wear`.
- JDK 21 requires Java 21+ on CI/CD pipelines.
