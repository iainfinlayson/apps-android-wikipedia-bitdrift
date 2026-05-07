# Android (Kotlin/Java) Integration

This file provides the workflow and placement guidance. For exact API signatures and code examples, use $bd-docs to look up the relevant topic at each step.

---

## Detect project structure

Run these before making any changes — they determine syntax choices and which integrations to recommend:

```bash
# Build system: Groovy (.gradle) vs Kotlin DSL (.gradle.kts)
ls app/build.gradle app/build.gradle.kts 2>/dev/null

# Version catalog (modern AGP projects)
ls gradle/libs.versions.toml 2>/dev/null

# Existing bitdrift SDK
grep -ri "io.bitdrift\|bitdrift" app/build.gradle* build.gradle* gradle/libs.versions.toml 2>/dev/null | head -5

# Language: Kotlin vs Java
find app/src/main -name "*.kt" 2>/dev/null | head -3
find app/src/main -name "*.java" 2>/dev/null | head -3

# Libraries that have dedicated bitdrift integrations
grep -iE "timber|okhttp|retrofit|apollographql" app/build.gradle* gradle/libs.versions.toml 2>/dev/null | head -10

# Application class (where Logger.start() goes)
find app/src/main -name "*.kt" -o -name "*.java" 2>/dev/null | xargs grep -l "Application()\|: Application" 2>/dev/null | head -3
```

**What to determine:**

| Signal | Impact |
|--------|--------|
| `build.gradle.kts` present | Use Kotlin DSL syntax in all examples |
| `gradle/libs.versions.toml` present | Add bitdrift to the version catalog; reference via `libs.*` in build files |
| Existing `io.bitdrift` entries | SDK already installed — skip to instrumentation categories |
| Timber detected | Recommend `capture-timber` integration |
| OkHttp / Retrofit detected | Recommend OkHttp auto-instrumentation |
| Apollo GraphQL detected | Recommend `capture-apollo` integration |
| No Application subclass | Will need to create one for `Logger.start()` |

---

## New installation

Only needed when the SDK is not yet in the project. This adds the dependency and gets `Logger.start()` running. Once verified, move to the instrumentation categories below.

**After every build:** check for type name conflicts introduced by the Capture SDK (common: `Configuration`, `Logger`). Fix by qualifying existing types with their module name before asking the user to rebuild.

### Step 1 — Get the SDK key

Ask the user for their bitdrift SDK key (found in the bitdrift portal under Company Settings → SDK Keys). Tell the user you're ready and ask for confirmation before proceeding.

### Step 2 — SDK dependency

Add the Capture SDK as a Gradle dependency.

**$bd-docs:** look up `android quickstart gradle capture`

**Finding the latest version:** Query Maven Central for the latest published version:

```bash
curl -s "https://central.sonatype.com/solrsearch/select?q=g:io.bitdrift+AND+a:capture&sort=v+desc&rows=1&wt=json"
```

The response JSON contains `response.docs[0].v` with the latest version (e.g., `0.22.16`). Use this in the dependency declaration below.

**If `gradle/libs.versions.toml` detected:** Add entries to the version catalog first, then reference via `libs.*`:

```toml
[versions]
bitdrift = "<version>"

[libraries]
bitdrift-capture = { module = "io.bitdrift:capture", version.ref = "bitdrift" }

[plugins]
bitdrift-capture = { id = "io.bitdrift.capture-plugin", version.ref = "bitdrift" }
```

Then in `app/build.gradle.kts`: `implementation(libs.bitdrift.capture)` and `alias(libs.plugins.bitdrift.capture)`.

**If no version catalog (direct dependencies):**
- Add `io.bitdrift:capture:<version>` to `app/build.gradle.kts` (or `.gradle`)
- Add `io.bitdrift.capture-plugin` to the `plugins {}` block

**Both paths:**
- The Gradle plugin enables auto network instrumentation + ProGuard/R8 mapping upload
- Min SDK: API 23

**Verify:** Ask the user to build. Confirm it compiles cleanly — no unresolved dependencies or type errors.

### Step 3 — SDK initialization

Add the SDK import and call `Logger.start()` at app launch. Start with a **fixed session strategy** — it creates a new session on every launch, making it easy to verify each build.

**$bd-docs:** look up `Logger.start session strategy configuration`

**Placement tips:**
- Call `Logger.start()` in `Application.onCreate()` — before any other initialization
- If using Jetpack Startup, add `ContextHolder` as a dependency in your `Initializer`
- If disabling auto-init, call `AppInitializer.getInstance(applicationContext).initializeComponent(ContextHolder::class.java)` before `Logger.start()`
- Start with `SessionStrategy.Fixed` for easy verification (new session per launch)

**Verify:** Ask the user to build and run the app on an emulator or device, then check logcat for SDK initialization. Filter with:

```
adb logcat | grep -i "bd_"
```

**Success** — look for these logs (in order):
1. `bd_logger::builder` — `bitdrift Capture SDK: "<version>"` (SDK loaded)
2. `bd_device` — `bitdrift Capture device ID: "<uuid>"` (device registered)
3. `bd_logger::builder` — `Successfully acquired directory lock for SDK directory` (storage ready)
4. `bd_session::fixed` or `bd_session::activity_based` — `bitdrift Capture initialized with session ID: "<uuid>"` (session started)

**Failure — bad API key:**
- `bd_api::api` — `failed to authenticate with the backend: invalid API key in x-bitdrift-api-key`
- Fix: double-check the SDK key string passed to `Logger.start()`. Keys are found in the bitdrift portal under Company Settings → SDK Keys.

Once you see the session ID log, the SDK is running. Offer the user two options to confirm the session reached the backend:

1. **Open in browser** — use $bd-cli: `bd timeline open <session_id>` (opens the session in the bitdrift web UI)
2. **Inspect from CLI** — use $bd-cli: `bd timeline logs <session_id>` (fetches the session timeline directly)

Extract the session ID from the `bd_session::fixed` or `bd_session::activity_based` log line. Either option confirms end-to-end connectivity.

---

## Recommend integrations

Based on the detection phase, propose a concrete plan. Lead with what you found:

| Detected | Recommend |
|----------|-----------|
| Timber | Log forwarding via `capture-timber` — captures existing logs with zero new call sites |
| OkHttp / Retrofit | Network monitoring via Gradle plugin auto-instrumentation |
| Apollo GraphQL | Network monitoring via `capture-apollo` interceptor |
| Fragment / Activity navigation | Screen view tracking at navigation points |
| None of the above | Manual log forwarding + manual HTTP logging |

Present the recommended categories to the user and ask which they want to add. Then jump to the relevant sections below.

---

## Instrumentation categories

Each category is standalone. Jump directly to whichever one the user needs — whether they just finished a new install or already had the SDK set up. For each, fetch the API details from docs first.

### Log forwarding

Forward existing logs from Timber (or other logging wrappers) to bitdrift. This captures existing instrumentation with no new log call sites needed.

**Detect Timber:** Search the project for `timber` in `build.gradle.kts` / `build.gradle` dependencies, or `import timber.log.Timber` in source files.

**If Timber is detected:**

**$bd-docs:** look up `timber integrations log forwarding`

Find the latest `capture-timber` version:

```bash
curl -s "https://central.sonatype.com/solrsearch/select?q=g:io.bitdrift+AND+a:capture-timber&sort=v+desc&rows=1&wt=json"
```

Read `response.docs[0].v` for the version. Then:

- Add `io.bitdrift:capture-timber:<version>` dependency
- Call `Timber.plant(CaptureTree())` after `Logger.start()`

**If no Timber:** Forward logs manually in the existing logging wrapper, matching the source level to the correct bitdrift method:

| Source level | bitdrift method |
|---|---|
| `Log.v` / verbose | `Logger.logTrace { msg }` |
| `Log.d` / debug | `Logger.logDebug { msg }` |
| `Log.i` / info | `Logger.logInfo { msg }` |
| `Log.w` / warn | `Logger.logWarning { msg }` |
| `Log.e` / error | `Logger.logError { msg }` |

Preserving level semantics keeps bitdrift workflows and filters meaningful — an `error` in the source should be an `error` in bitdrift.

**Verify:** Build and run, confirm log messages appear in the bitdrift timeline.

### Network monitoring

Instrument HTTP traffic automatically.

**Detect libraries:** Search `build.gradle.kts` / `build.gradle` dependencies for:

| Signal | Library |
|--------|---------|
| `com.squareup.okhttp3:okhttp` or `okhttp3` imports | **OkHttp** |
| `com.apollographql.apollo3` or `com.apollographql.apollo` | **Apollo GraphQL** |

**$bd-docs:** look up `OkHttp network http instrumentation`

**If OkHttp is detected:**

- **Gradle plugin (preferred):** `bitdrift { instrumentation { automaticOkHttpInstrumentation = true } }`
- **Manual:** Add `CaptureOkHttpEventListenerFactory` to your OkHttpClient builder

**If Apollo GraphQL is detected:**

Find the latest `capture-apollo` version:

```bash
curl -s "https://central.sonatype.com/solrsearch/select?q=g:io.bitdrift+AND+a:capture-apollo&sort=v+desc&rows=1&wt=json"
```

Read `response.docs[0].v` for the version. Then:

- Add `io.bitdrift:capture-apollo:<version>` dependency
- Add the `CaptureApolloInterceptor` to your `ApolloClient.Builder`

**If neither:** Use the manual HTTP logging API — `**$bd-docs:** look up `http traffic logs manual``

**Verify:** Trigger a network request and confirm HTTP events appear in the timeline.

### Screen views

Track navigation to power Sankey diagrams, funnels, and user journeys.

**$bd-docs:** look up `screen view automatic instrumentation`

- Call `Logger.logScreenView("ScreenName")` in:
  - `Fragment.onResume()` for Fragment-based navigation
  - `Activity.onResume()` for Activity-based navigation
  - Jetpack Compose: `LaunchedEffect` or `DisposableEffect` in each screen composable
  - Jetpack Navigation: `NavController.addOnDestinationChangedListener`
- Add to **every** screen for complete user journey data

**Verify:** Navigate between screens and confirm `_screen_view` events appear.

### TTI (Time to Interactive)

Record how long the app takes to become interactive after a cold launch.

**$bd-docs:** look up `TTI app launch time interactive`

- Record the start time at the beginning of `Application.onCreate()`
- Call `Logger.logAppLaunchTTI(duration)` once the first meaningful frame is rendered or the user can interact
- Call exactly once per cold launch

**Verify:** Cold-launch the app and confirm `_app_launch_tti` appears with a plausible duration.

### Structured fields

Attach metadata to all subsequent logs (user ID, account type, experiment variants).

**$bd-docs:** look up `fields addField`

- `Logger.addField("user_id", userId)` after login
- Field names starting with `_` are reserved

### Spans

Instrument discrete operations with start/end timing (API calls, rendering, checkout flow).

**$bd-docs:** look up `spans startSpan`

- `Logger.startSpan(name, level, fields)` / `span.end(result)`
- Use `Logger.trackSpan("name", level) { ... }` for auto-close

### Feature flag exposure

Record which variant a user sees at the moment of divergence.

**$bd-docs:** look up `feature flag exposure`

- Record at the **moment of divergence** — when the flag value affects what the user sees

### Crash reporting / session linking

Link bitdrift session context to your crash reporter.

**$bd-docs:** look up `crash fatal issues session linking`

- Pass `Logger.sessionUrl` to your crash reporter as a custom key
- Use `SessionStrategy.ActivityBased()` when crash reporters report on next launch

### ProGuard / R8 mapping upload

**$bd-docs:** look up `proguard mapping debug symbols`

- The Gradle plugin handles automatic upload when configured

### Analytics event forwarding

Forward existing analytics events (Amplitude, custom event client, etc.) to bitdrift at the single submission point:

```kotlin
Logger.logInfo(mapOf("analytics_event_name" to eventName) + eventProperties.mapKeys { "analytics_${it.key}" }) { "analytics_event" }
```
