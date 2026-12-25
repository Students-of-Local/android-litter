# Litter for Android

The Android app of [Local Studio](https://github.com/Students-of-Local/local-studio). It pairs with a computer running Local Studio, shows every thread on it live and continues the work: read, send, steer, stop, start, review changes, commit, push. It runs no agent, has no account and no server of its own. The iPhone app is [ios-litter](https://github.com/Students-of-Local/ios-litter).

## Architecture

- `kit/`: a Rust library that only re-exports `local-studio-remote`, a crate of the local-studio repo that holds the wire types, the encrypted link and the phone's engine: pairing, choosing a route, reconnecting, the disk cache, the outbox, merging what streams in. A change to any of that lands in local-studio (`remote/`, rows in `spec/remote.md`), then the kit's lockfile moves here.
- `app/`: Kotlin and Jetpack Compose, minSdk 26.
- The app draws `Change`s and calls `Phone` methods. It never parses the wire, never retries, never merges, never sorts the inbox. Logic the iPhone app needs too goes into `local-studio-remote`.

## Rules

- A behavior both apps have looks and reads the same on both, each with its platform's own controls.
- What the app shows is a value. A `Change` turns one value into the next in a pure function; only `Store` touches the phone, the screen stack and Android. No flag that another callback has to clear. The scroll position is the list's own, read as a `Reading`: `Reading.afterRow` says where it goes when a row changes height.
- A streamed token redraws one row. Lists are lazy and keyed by item id. No Markdown parsing on the main thread for items that did not change.
- The device key lives in the Keystore and never leaves the device. No analytics, no third party hears about a pairing or a thread.
- Nothing claims notifications while the app is closed: there is no push service.
- No code comments, no dead code, no library where the platform has the thing.
- The store identity is fixed: `com.sigkitten.litter.android`. Version numbers only go up.
- The app does not ship by itself: no workflow uploads to Google Play.

## Build

- JDK 17, the Android SDK, `ANDROID_NDK_HOME`, `rustup`: `./gradlew :app:assembleDebug :app:lintDebug`. Gradle runs `tools/kit.sh` first.
- Against a local checkout of local-studio: set `KIT_CARGO_CONFIG` to `patch."https://github.com/Students-of-Local/local-studio".local-studio-remote.path="<checkout>/remote"`. Never commit that path.
- A host to test against, without a window: `local-studio-host --pair` from the local-studio repo prints a pairing link and its QR code.
- Against a real host, which CI does on every push: `tools/flow/get-host.sh <dir>` builds the host `kit/Cargo.lock` pins, on Linux x86-64. The model is a stub, so it needs no account. Then `python3 tools/flow/android.py <empty dir> <dir>/local-studio-host <dir>/engine/eukhe <folder for screenshots>` drives the app installed on the one connected emulator: pair, send, run a tool, read its changes, lose the network, Stop, leave the app, search, restart without the computer. A change to what a screen says changes the words this script looks for.
