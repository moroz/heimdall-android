# Heimdall for Android

Offline Android 14+ solo table built for Pixel 10a. Choose Runner or Corp, pick a matchup and tap a card to read it or play it. Scroll the servers sideways to reach remotes. Tap Games to leave a table. The app saves the seed and actions in local SQLite after each decision. Keep the app installed to retain your games.

Gameplay, the 18-chapter handbook, deck imports and card rules run offline. Use Card scans to opt into Wi-Fi-only downloads from the web app’s image service, or import a ZIP of your own scans. Scans are stored once per printing in private app storage. No Claude, accounts or multiplayer. It uses the same Jinteki implementation and scripted opponents as the desktop game. Bot strategy is limited and some card prompts may need Undo.

## Deck library

Use **Deck builder** for 16 Runner and 18 Corp presets. Choose a list to inspect cards, use it, copy Jinteki text or build a copy. Custom lists can be renamed, edited, cloned and removed. Tap **+ New** to start with an identity, or **Import** to paste a list. Drafts are excluded from matchmaking until validated.

The deck library uses a private SQLite database. Version 0.2 deck files migrate at startup. Deck edits create new immutable revisions so previously saved games keep their original card counts. Preset positions must remain append-only.

## Card pool

All 288 distinct cards from original Core, Creation and Control and the six Genesis packs are in the builder and handbook. Use the Genesis filter or search by pack name. Choose Card scans → All cards on Wi-Fi to cache the entire pool. The game uses current Jinteki rules text, including for later reprints. Custom combinations and bot handling of unusual prompts have limited testing.

## Build

Use JDK 21, Gradle 9.8, Python 3 and the Android 36 SDK with build-tools 36.0.0. Set ANDROID_HOME and NETRUNNER_ROOT to your SDK and the [game checkout](https://github.com/moroz/netrunner/tree/aec6676f3d89c5359f0285a5862b87cde5a44f5c) respectively. Prepare the checkout using its docs/GAMEPLAY.md and headless jars task.

```sh
./engine.sh
gradle assembleDebug
```

For updates to the installed release, transfer your age private key securely to `~/.config/mise/private.txt` and restrict its permissions to your user. The encrypted signing configuration lives in `signing/mise.toml`. Keep the private key outside the checkout. Run Gradle from the repository root so it does not inherit the signing credentials.

```sh
gradle assembleRelease
(
  cd signing
  mise trust
  MISE_EXPERIMENTAL=1 MISE_AGE_KEY_FILE="$HOME/.config/mise/private.txt" mise exec -- ../sign.sh
)
```

The verified signed APK is written to `build/Heimdall.apk`.

The engine is AOT compiled before DEX conversion. Android uses opaque random event IDs and the Java 8 access path in Clojure's Reflector. The upstream Jinteki license ships in assets. Clojure is EPL 1.0, see https://clojure.org/community/license. Reflector.java with the Android compatibility change is included in the APK.

## Emulator checks

On a disposable emulator with airplane mode enabled, install the debug build and start the isolated test activity.

```sh
adb -e shell am start -n fr.gyatt.heimdall.offline.debug/fr.gyatt.heimdall.Smoke
adb -e logcat -s Heimdall
```

This runs both seats against all eighteen Corp lists, replays the saved actions and checks turn and winner. Cases 0, 10, 12, 16, 24, 27 and 32–35 continue to the end of the game. It does not touch the live SQLite database. The debug package has its own data directory. Tests also cover the v0.2 NEXT Design migration, Genesis printing IDs, drafts, edits and recovery after removing a list.
