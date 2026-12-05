# Dependency Version Freeze — QuestionBank

Last reviewed: 5 December 2026  
Policy: keep versions explicit and coordinated; do not upgrade one Android build-system component in isolation.

## Build toolchain currently pinned

| Component | Pinned version | Project setting |
|---|---:|---|
| Android Gradle Plugin | 8.13.2 | root `build.gradle.kts` |
| Kotlin Gradle Plugin | 2.4.21 | root `build.gradle.kts` |
| Kotlin Compose compiler plugin | 2.4.21 | root `build.gradle.kts` |
| KSP | 2.3.12 | root `build.gradle.kts` |
| Gradle wrapper | 8.14.3 | `gradle/wrapper/gradle-wrapper.properties` |
| JDK used by CI | 17 | GitHub Actions workflows |
| Java/Kotlin bytecode target | 17 | `app/build.gradle.kts` |
| compileSdk / targetSdk / minSdk | 36 / 36 / 26 | `app/build.gradle.kts` |

The current KGP 2.4.21 compatibility band includes Gradle 7.6.3–9.7.0 and AGP 8.5.2–9.3.1. The current KSP 2.3.12 requirements include KGP 2.3.20–2.4.x, AGP 8.13.0+, Gradle 8.13+ and JDK 17+. AGP 8.13 requires Gradle 8.13 or later. The project's selected combination (KGP 2.4.21, AGP 8.13.2, KSP 2.3.12, Gradle 8.14.3, JDK 17) is within those published compatibility ranges.

## AndroidX and rendering libraries currently pinned

| Library/group | Pinned version | Notes |
|---|---:|---|
| Compose UI / Foundation / tooling / UI tests | 1.11.4 | Explicitly aligned; not using a BOM |
| Compose Material 3 | 1.4.0 | Independently pinned |
| Activity Compose | 1.12.3 | Independently pinned |
| Navigation Compose | 2.9.8 | Independently pinned |
| Paging Compose | 3.4.2 | Present; adopting Paging for question cards remains deferred |
| Lifecycle ViewModel Compose / Runtime Compose | 2.10.0 | Same release line |
| WorkManager KTX | 2.12.0 | Independently pinned |
| Room runtime / KTX / compiler | 2.8.5 | KSP compiler uses the same Room version |
| Bundled SQLite driver | 2.7.1 | Room's configured SQLite driver |
| RaTeX Android | 0.1.15 | Formula rendering compatibility is tested separately |

## Why Compose is not upgraded in this performance patch

As of 2 December 2026, the AndroidX release page lists Compose UI 1.13.1 as stable. However, Compose 1.12.0 and later require compileSdk 37 and AGP 9.2.0 or later. This project currently targets compileSdk 36 and pins AGP 8.13.2. Therefore, replacing Compose 1.11.4 with 1.12/1.13 alone would violate the project's current toolchain constraint. Keep Compose 1.11.4 for this patch. A later Compose upgrade must be a coordinated build-toolchain change: update compileSdk, AGP, Gradle/Kotlin/KSP as required, then run all JVM, Room/KSP, UI, instrumented, and device tests before merging.

Room 2.8.5 is a released stable version (9 September 2026) and remains pinned. No dependency version was changed in v0.2.99; the same frozen pins are retained from v0.2.98.

## Upgrade checklist

1. Check the official compatibility tables and release notes for every updated component.
2. Change the version pins together only where compatibility requires it; retain explicit versions until the project deliberately adopts a tested BOM or version catalog.
3. Run `./gradlew --no-daemon clean testDebugUnitTest assembleDebug compileDebugAndroidTestKotlin assembleRelease`.
4. Run both GitHub Actions workflows, including migration tests and instrumented UI journeys.
5. Install over the previous debug build without uninstalling; verify the fixed debug signing certificate and confirm Room migration preserves all stored questions, media references, categories, papers, and saved selections.
6. Measure list-open, scroll, image decode, and formula-render performance on the same physical devices before and after the upgrade.

## Official compatibility references

- Android Gradle Plugin / Gradle compatibility: https://developer.android.com/build/releases/about-agp
- Kotlin Gradle Plugin compatibility: https://kotlinlang.org/docs/gradle-configure-project.html
- KSP requirements: https://kotlinlang.org/docs/ksp-overview.html
- Compose release notes: https://developer.android.com/jetpack/androidx/releases/compose-ui
- Compose compileSdk / AGP requirements: https://developer.android.com/develop/ui/compose/setup-compose-dependencies-and-compiler
- Room release notes: https://developer.android.com/jetpack/androidx/releases/room
