# AppCloner

Clone any installed Android app and run multiple instances with different accounts on the same device. Run two WhatsApp accounts, multiple game profiles, or separate work/personal versions of any app.

<p align="center">
  <img src="screenshots/app_list.png" width="250" alt="App List" />
  <img src="screenshots/clone_success.png" width="250" alt="Clone Success" />
  <img src="screenshots/my_clones.png" width="250" alt="My Clones" />
</p>

## How It Works

1. Select an app from your installed apps list
2. Customize the clone name and icon color
3. AppCloner extracts the APK, patches the package name in the binary manifest
4. Re-signs the APK with a self-generated key (V1 + V2 signing)
5. Installs the clone as a completely separate app with isolated data

Each clone gets its own package name (e.g., `com.whatsapp.clone1`), data directory, and permissions — fully independent from the original.

## Features

- **App Discovery** — Browse and search all installed user apps
- **Custom Clone Names** — Name your clone before creating it (e.g., "WhatsApp Work")
- **Icon Color Tint** — Pick a color to visually distinguish clones
- **One-Tap Cloning** — Select an app, customize, and clone with a single flow
- **Clone Management** — View all clones with health status indicators
- **Launch from App** — Tap a clone in My Clones to open it directly
- **Clone Count Badge** — See how many clones each app has at a glance
- **Uninstall Clones** — Remove cloned apps directly from AppCloner
- **Update Detection** — Background checks every 6 hours; notifies when original app updates
- **Split APK Support** — Clones apps with multiple APKs (base + config splits)
- **Pull to Refresh** — Swipe down to refresh app list or clone status

## Tech Stack

| Component | Technology |
|-----------|-----------|
| Language | Kotlin |
| UI | Jetpack Compose + Material3 |
| Architecture | MVVM |
| DI | Hilt |
| Database | Room |
| Background Work | WorkManager |
| APK Signing | [apksig](https://developer.android.com/studio/command-line/apksigner) (Google's official library) |
| Manifest Patching | Binary AXML string pool manipulation |
| Certificate Generation | Bouncy Castle |
| Min SDK | 26 (Android 8.0) |
| Target SDK | 35 |

## Setup & Run

### Prerequisites

- Android Studio (latest stable)
- JDK 17
- Android device or emulator (API 26+)

### Steps

1. **Clone the repo**
   ```bash
   git clone https://github.com/AkashM398/appcloner.git
   cd appcloner
   ```

2. **Open in Android Studio**
   - `File` > `Open` > select the `appcloner` folder

3. **Wait for Gradle sync**
   - Accept any SDK/JDK install prompts
   - Wait for "BUILD SUCCESSFUL"

4. **Set up a device**
   - **Physical device (recommended):** Enable Developer Options + USB Debugging
   - **Emulator:** Create a device in Device Manager with Google Play (API 34+)

5. **Run the app**
   - Select your device in the toolbar dropdown
   - Click the green Run button (`Shift+F10`)

6. **Grant permissions**
   - Enable "Install from unknown sources" for AppCloner in Settings
   - Allow notification permission for update alerts

### Install some apps to clone

The emulator has few user apps by default. Install apps via Play Store or:
```bash
adb install path/to/some-app.apk
```

## Project Structure

```
app/src/main/java/com/appcloner/
├── data/
│   ├── db/          # Room database, DAO, entities
│   ├── model/       # Data classes (InstalledApp, CloneStatus, etc.)
│   └── repository/  # AppRepository, CloneRepository
├── domain/
│   └── pipeline/    # APK cloning pipeline
│       ├── ApkExtractor.kt      # Copies APK to working directory
│       ├── ManifestPatcher.kt   # Patches package name in binary AXML
│       ├── ApkSigner.kt         # Signs APK with V1+V2
│       ├── ApkInstaller.kt      # Installs via PackageInstaller API
│       └── CloningPipeline.kt   # Orchestrates all steps
├── ui/
│   ├── applist/       # App selection with search & clone badges
│   ├── cloning/       # Clone customization & progress
│   ├── clonemanager/  # Clone management (launch, uninstall)
│   ├── navigation/    # Nav graph and screen routes
│   └── theme/         # Material3 dynamic theme
├── worker/            # WorkManager for update monitoring
├── notification/      # Update notifications
├── receiver/          # Install result & package update receivers
└── util/              # Signing key manager, storage utils
```

## How Cloning Works (Technical)

1. **Extract** — Copy the source APK (and split APKs) to a working directory
2. **Patch** — Parse the binary `AndroidManifest.xml` AXML format, locate strings in the string pool matching the original package name, replace them with the clone package name, rebuild the string pool with correct offsets
3. **Sign** — Generate a PKCS12 keystore with a self-signed certificate (Bouncy Castle), sign all APKs with V1+V2 schemes using Google's `apksig` library
4. **Install** — Use `PackageInstaller.Session` API to install all APKs (base + splits) in a single session

## Permissions

| Permission | Why |
|-----------|-----|
| `REQUEST_INSTALL_PACKAGES` | Install cloned APKs |
| `REQUEST_DELETE_PACKAGES` | Uninstall cloned APKs |
| `QUERY_ALL_PACKAGES` | List installed apps |
| `POST_NOTIFICATIONS` | Update available alerts |
| `FOREGROUND_SERVICE` | Background cloning for large APKs |

## Limitations

- **No auto-updates** — Clones don't receive Play Store updates (different package name). Use the built-in update detection + re-clone flow instead.
- **Some apps detect clones** — Banking and security apps with `REQUIRE_SECURE_ENV` may refuse to run as clones.
- **Re-signing breaks original signatures** — Google Play services features (like in-app purchases) may not work in clones.
- **Clone app name** — The launcher shows the original app name. Custom names only appear within AppCloner's clone manager.
- **Storage overhead** — Each clone is a full copy of the APK + its own data directory.

## License

MIT
