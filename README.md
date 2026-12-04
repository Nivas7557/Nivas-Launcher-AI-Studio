# Shree TV Home

Lightweight native Android TV home launcher (`shree.tvhome`) built in pure Kotlin (`minSdk 21`, `compileSdk 34`, zero third-party libraries) with a frosted crystal-glass UI, precision architectural CAD vector iconography, fixed prime-focus conveyor navigation, and low APK/RAM footprint.

## Key Features

- **Fixed Prime-Focus Conveyor Shelf (`3×N`)**: Fixed center/prime focus anchor (configurable across slots in Customize) where app icons shift smoothly into focus along **Horizontal**, **Vertical**, **Diagonal**, or **Zig-Zag** traversal paths without jarring layout jumps.
- **Architectural Crystal-Glass UI**: Unified frosted glass containers, optical rim strokes, dynamic theme-contrast text colors, crisp halo shadows readable at 10–15 ft TV viewing distances, and precision CAD duo-tone vector glyphs across the launcher icon, TV banner, top header bar, and all drawers.
- **Zero-Rebuild Panel Architecture**: Persistent cached drawers (`PanelHub`) and inline expandable sub-menus (`InlineStyleSubMenus`) with natural D-Pad navigation and live left/right previewing before commit.
- **Dynamic Visual & Hardware Controls**: Built-in Mood Presets, Glass Themes, Accent Glows, smart/time-of-day Live Canvas Backdrops, custom cropped gallery wallpaper & avatar, real-time Clock & Weather stage widget, Wi-Fi scanner with live IP/link/gateway ping telemetry, Bluetooth/inputs/storage subpanels, Display brightness/eye-care tint, Sleep Timer reminders, and Notification Listener alerts.
- **Compact Pure-Kotlin Build**: Uses `R8` minification, resource shrinking, SQLite persistence (`core/db`), and procedural `Canvas` drawing to produce ~235 KB APKs with zero external dependencies.

## Tech Stack & Build Configuration

- **Language**: Kotlin (`JVM 17`)
- **SDK**: `compileSdk 34`, `targetSdk 34`, `minSdk 21`
- **Dependencies**: None (Android framework APIs only)
- **Local Build**:
  ```bash
  ./gradlew assembleDebug
  ```
  Output APK: `app/build/outputs/apk/debug/app-debug.apk`
- **CI Pipeline**: `.github/workflows/build-apk.yml` verifies APK integrity via `aapt2` and rotates builds to the configured private APK storage repository with a persistent debug keystore.

## Repository Tree & File Guide

```text
shree_tvhome/
├── .github/
│   └── workflows/
│       └── build-apk.yml                              # CI pipeline to build, verify (aapt2), and rotate debug APKs
├── app/
│   ├── build.gradle                                   # App module SDK config, R8 shrinking, signing, and lean packaging rules
│   ├── proguard-rules.pro                             # R8 keep rules and log/assertion stripping for smaller APK & RAM use
│   └── src/
│       └── main/
│           ├── AndroidManifest.xml                    # TV launcher activity, permissions, receiver, and notification service
│           ├── res/
│           │   ├── drawable/
│           │   │   └── tv_banner.xml                  # API 21-23 pure-vector Android TV architectural pavilion banner
│           │   ├── drawable-v24/
│           │   │   └── tv_banner.xml                  # API 24+ gradient-shaded 320x180dp Android TV banner
│           │   ├── drawable-v26/
│           │   │   ├── ic_launcher_background.xml     # Obsidian-sapphire CAD blueprint backdrop layer
│           │   │   └── ic_launcher_foreground.xml     # Cantilevered crystal pavilion + chamfered "S" monolith foreground
│           │   ├── mipmap-anydpi-v26/
│           │   │   ├── ic_launcher.xml                # Adaptive square launcher icon definition
│           │   │   └── ic_launcher_round.xml          # Adaptive round launcher icon definition
│           │   └── values/
│           │       └── strings.xml                    # App display name and localized text resources
│           └── java/
│               └── shree/
│                   └── tvhome/                      # Main package: entry point, navigation, home UI, and panel hub
│                       ├── MainActivity.kt          # Main activity lifecycle, receivers, intents, and screen coordination
│                       ├── FocusRouter.kt           # Natural D-Pad directional focus routing across bars, panels, and rows
│                       ├── HomeScreen.kt            # Homepage layout container for header, favorites, grid, and stage area
│                       ├── PanelHub.kt              # Persistent drawer controller managing panel caching and transitions
│                       ├── TopHeaderBar.kt          # Top bar with profile greeting, voice, RAM, Wi-Fi, and panel triggers
│                       │
│                       ├── core/                      # Core state, SQLite storage, themes, motion, backdrop, and system APIs
│                       │   ├── AppSettings.kt         # Single source of truth for preferences and live style listeners
│                       │   ├── Themes.kt              # Glass palettes, accents, focus cell/path specs, and dynamic contrast rules
│                       │   ├── AnimationController.kt # Centralized motion styles, interpolators, focus and panel animations
│                       │   ├── LiveBackdrop.kt        # Smart/time-based live canvas scenes and sampled gallery wallpaper engine
│                       │   ├── LayoutMetrics.kt       # Shared dp scaling, layout helpers, app query helper, and color blending
│                       │   ├── DeviceSpecs.kt         # Dynamic detection of TV inputs, audio outputs, Bluetooth, and settings
│                       │   ├── AlertsListener.kt      # Real-time notification listener feeding live alerts to the alerts panel
│                       │   ├── SleepReminderReceiver.kt # Scheduled bedtime/morning reminder receiver respecting Do Not Disturb
│                       │   ├── MoodPresets.kt         # One-tap mood presets linking theme, accent, motion, and backdrop cleanly
│                       │   └── db/                    # Lightweight native SQLite cache & preset persistence layer
│                       │       ├── LauncherCacheDbHelper.kt    # SQLite schema & upgrade lifecycle helper
│                       │       ├── LauncherCacheRepository.kt  # CRUD repository for background configs and user presets
│                       │       ├── BackgroundConfigEntity.kt   # Persisted backdrop mode/photo transform record
│                       │       └── UserPresetEntity.kt         # Persisted custom mood/preset snapshot record
│                       │
│                       ├── design/                    # Visual UI components for app shelves, conveyor grid, clock, and icons
│                       │   ├── AppsShelfDesign.kt     # Populates hidden ribbon, favorites row, and fixed conveyor catalog
│                       │   ├── CinemaConveyorShelf.kt # Fixed prime-focus 3xN conveyor engine & Horizontal/Vertical/Diagonal/ZigZag paths
│                       │   ├── SpatialGridDesign.kt   # Grid layout and D-Pad movement helpers with smooth tile transitions
│                       │   ├── AppTileDesign.kt       # Builds app tiles with LRU icon cache, nameplates, focus, and actions
│                       │   ├── FocusAppGlowDesign.kt  # Renders tile shape clipping, glass sheen, and cached focus glow shaders
│                       │   ├── GreetingCardDesign.kt  # Time-aware greeting chip with avatar cutout, architectural glyph, and shimmer
│                       │   ├── ClockWeatherCardDesign.kt # Analog/digital clock and live city weather stage widget
│                       │   ├── AppMenuDialogDesign.kt # Context dialog for favorite ordering, hide/unhide, info, and uninstall
│                       │   └── VectorGlyphDesign.kt   # Precision CAD duo-tone Canvas vector icon renderer (zero bitmap bloat)
│                       │
│                       └── panels/                    # Feature drawers orchestrated in-place by PanelHub
│                           ├── PanelSurfaceKit.kt     # Shared frosted crystal-glass drawables, badges, sliders, and action rows
│                           ├── StyleCustomizePanel.kt # Priority-ordered 2-column Customize Studio for themes, shelf, and motion
│                           ├── InlineStyleSubMenus.kt # Smooth inline accordion sub-menus with live preview & D-Pad exit routing
│                           ├── QuickControlsPanel.kt  # Quick hardware tiles, volume/brightness sliders, eye comfort, and OS shortcuts
│                           ├── ClockWidgetPanel.kt    # Clock & weather widget options (city, format, stage behavior)
│                           ├── PictureAudioPanel.kt   # Picture modes, brightness/warmth, sleep timer, audio, inputs, BT, storage
│                           ├── WifiPanel.kt           # Wi-Fi toggle, live link/IP/ping stats, scan, and connection dialog
│                           ├── WallpaperPanel.kt      # Smart modes, live scenes, and gallery wallpaper fit/zoom/pan/aura tools
│                           ├── AlertsPowerPanel.kt    # Live notifications list, DND toggle, ambient mode, and refresh actions
│                           └── AvatarEditorPanel.kt   # Profile name editor and circular avatar zoom/pan cropper dialog
├── build.gradle                                       # Root Gradle plugin version declarations
├── gradle.properties                                  # Gradle JVM memory and AndroidX / R8 build flags
├── settings.gradle                                    # Root project name, module inclusion, and repository policy
└── README.md                                          # Project overview and file-by-file documentation guide
```
