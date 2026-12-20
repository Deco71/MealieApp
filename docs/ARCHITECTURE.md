# Architecture

This document records the design decisions behind MealieApp, so contributors
know not only *what* the code does but *why*.

## Goals

- **Phone app**: a full Mealie client, covering what the Mealie web app offers:
  recipes, meal plans, shopping lists, cookbooks and organizers (categories,
  tags, tools, foods, units).
- **Wear OS app**: read-only, always on the wrist: recipes, the meal plan and
  shopping lists. It keeps a local cache and stays usable offline.

## Platform choices

| Decision | Value | Why |
|---|---|---|
| Mealie server | **v3 and later only** | One API to support. v3 scopes meal plans and shopping lists by household (`/api/households/...`). Older servers are rejected at login with a clear message. |
| Language / UI | Kotlin, Jetpack Compose, Compose for Wear OS | |
| HTTP client | **Ktor** | Works in Kotlin Multiplatform, so an iPhone / Apple Watch app could share the API layer later. |
| minSdk | **35** (Android 15, Wear OS 5.1) | Simpler code; covers current phones and watches. |
| targetSdk | Latest | Play Store requirement and current privacy behaviour (see *Android 17 local network access*). |

## Modules

```
mobile/   Phone app. The only module that talks to Mealie by default.
wear/     Watch app. Read-only UI, local cache, watch transports.
shared/   Code used by both: API models and client, transports, relay
          protocol, Data Layer paths, colours.
```

`shared/` must stay free of Android-only APIs where possible (Ktor,
kotlinx.serialization, coroutines), so it can become a Kotlin Multiplatform
module later. Platform-specific parts (Keystore, Data Layer) sit behind
interfaces.

## API client

`shared/.../api/MealieClient.kt` wraps the Mealie v3 REST API with Ktor:

- `app`: server info and the v3 check (`checkServer()`), `users`: the token's user,
  `recipes`, `mealPlans`, `shoppingLists`. More areas (cookbooks, organizers,
  foods, units) follow the same pattern.
- The token comes from a `tokenProvider`, so storage stays outside the client.
- The HTTP engine is injectable: OkHttp in the apps, a mock engine in tests,
  and later the watch's own transport.
- Models list only the fields the app uses and ignore the rest, so new
  Mealie fields never break parsing.
- **Updates are read-modify-write on raw JSON** (GET the object, change only
  the needed fields, PUT it back), or PATCH where Mealie supports it. Fields
  the app does not know are sent back untouched, so an older app never wipes
  data written by a newer Mealie.
- HTTP errors become `MealieApiException` (with `MealieUnauthorizedException`
  and `MealieNotFoundException`), carrying Mealie's own error detail.

## Phone UI

Screens are split so most of the UI can move to Compose Multiplatform if an
iOS app is ever made:

- A ViewModel holds one immutable state object and exposes plain functions.
- A screen composable only wires the ViewModel to a **stateless** content
  composable (`MealPlannerContent`, `SetupContent`) that takes state and
  action interfaces. Previews and screenshot tests use the content directly.
- Layout logic with no UI (`PlanLayout.kt`, `EntryEditor.kt`) is pure Kotlin
  and unit tested.
- Libraries are KMP-ready: Material 3, lifecycle ViewModel, Coil 3,
  kotlinx-datetime. The Android-only pieces are kept small: date formatting
  (`DateText.kt`), the Keystore token cipher and DataStore.
- Screenshot tests run on the JVM with Robolectric and Roborazzi:
  `./gradlew :mobile:testDebugUnitTest -Proborazzi.record` writes PNGs to
  `mobile/build/outputs/roborazzi/`.

## How the watch reaches Mealie

### The problem

Many self-hosted Mealie servers are reachable only on a home network or
through a VPN. Tests showed that when the watch uses the internet through the
phone over Bluetooth, its traffic **does not go through the phone's VPN**. The
watch reaches the server directly only when it is on the same network (for
example home Wi-Fi), or when the server is exposed publicly.

### Transports

All watch requests go through one interface, `MealieTransport`, with two
implementations. The API client, cache and UI above it are the same whichever
one is used.

- **`RelayTransport`** (phone relay): the watch sends the request to the phone
  over the Wearable Data Layer (`MessageClient.sendRequest`). On the phone,
  `RelayService`, a `WearableListenerService` started on demand by Google Play
  Services, calls Mealie with the phone's own URL, token and network (VPN
  included) and returns the raw answer. The phone app does not need to be
  running.
  The relay is not an open proxy: it only forwards requests to Mealie's
  `/api/` on the configured server, and only the operations the watch needs.
- **`DirectTransport`**: the watch calls Mealie itself with Ktor, on whatever
  network it has (Wi-Fi, LTE, or Bluetooth through the phone).

### Policy

- **Default: relay only.** The API token never leaves the phone.
- **Hybrid mode is opt-in.** Only then does the phone send the token (and the
  approved server certificate, see *Security*) to the watch. Turning it off
  deletes them from the watch.

With hybrid mode on:

1. **First request**: a GET is sent on both routes at once. If the direct
   route answers, the watch stays on direct until its first failure.
2. **Direct fails on a GET**: the same GET is retried on the relay right away,
   so the user sees no error, and the watch switches to relay mode.
3. **In relay mode**, the direct route is re-checked by duplicating a GET on
   both routes:
   - at most once every 60 seconds, and only when there are requests (no
     background polling);
   - at the next request after the watch's network changes (for example it
     joins or leaves a Wi-Fi network), so it switches back as soon as you get
     home.
4. **Timeouts**: short for direct (about 3 s to connect), because an
   unreachable VPN server shows up as a timeout; longer for the relay.

### Writes

Read-only is the current scope of the watch, but the transport rules already
cover writes (for example ticking off a shopping list item):

- A write is **never sent on both routes**: it could be applied twice.
- If a re-check is due before a write, the watch first sends a dummy GET
  (`/api/users/self`, which also confirms the token is valid) with a short
  timeout, then sends the write on the best route. If direct is slow to
  answer, the write goes through the relay.
- If a write fails on direct, it is retried on the relay **only if it surely
  never reached the server** (host not found, connection refused or connect
  timeout). After a timeout while waiting for the answer, the server may have
  applied it: the watch re-reads the state with a GET before retrying.
- Writes made while neither route works are queued and sent later; the UI
  updates optimistically.

### Performance

A relayed request costs about a second (waking the phone service, the
Bluetooth round trip, the call to Mealie). To keep the watch responsive:

- the watch shows cached data first and refreshes in the background;
- the phone reuses one HTTP client, so connections (and TLS) stay open;
- the watch asks for whole screens' worth of data in one relay request, and
  the phone returns only the fields the watch shows;
- images are scaled down on the phone, or left out of the relay.

## Security

- **API token**: Mealie API token from the user's profile; the app never
  stores the password. Kept encrypted with the Android Keystore, on the phone
  and, only with hybrid mode, on the watch.
- **Plain HTTP** is allowed, because servers behind a VPN often have no TLS,
  but the user must confirm a clear warning that the token travels
  unencrypted.
- **Self-signed certificates**: trust on first use (TOFU). The app shows the
  certificate's SHA-256 fingerprint; if the user accepts, that exact
  certificate is pinned and accepted from then on. If it changes, the app asks
  again. Certificates from user-installed CAs are also accepted. The app never
  accepts *any* certificate.
- **Data Layer**: encrypted between paired devices and limited to apps signed
  with the same key.

### Android 17 local network access

With targetSdk 37, Android 17 blocks connections to local network addresses
unless the user grants `ACCESS_LOCAL_NETWORK`. The connection is silently
dropped and shows up as a **connect timeout**, not as a permission error. The
phone app (and the relay service) must request and check this permission. The
watch will need it too when its targetSdk reaches 37.

## Phone background behaviour

The relay relies on Google Play Services waking `RelayService`. It does not
work if the user force-stops the app, or if an aggressive vendor battery
saver blocks it. Onboarding should ask the user to exclude the app from
battery optimisation, and the watch should tell "phone not reachable" apart
from "server not reachable".

## Proof of concept

The branch `demo/wear-vpn-test` contains the test app used to validate this
design: direct calls from the watch on each network, and the phone relay with
the phone app closed.
