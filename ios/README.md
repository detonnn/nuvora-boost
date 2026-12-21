# Nuvora Boost — iOS (SwiftUI)

Native iPhone implementation of **Nuvora Boost** (`com.nuvora.boost.ios`), built with **Swift 5.9**, **SwiftUI**, **Swift Concurrency**, and **MVVM**.

## Project Structure

```text
ios/
  project.yml
  NuvoraBoost/
    App/                # Entry point & native TabView navigation
    Core/
      Models/           # Domain models mirroring Android :domain
      Services/         # Telemetry, Sandbox/Files scanner, Keychain, Groq AI, History
      Utilities/        # Byte & timestamp formatters
    DesignSystem/       # Light/Dark/System theme tokens & reusable cards
    Features/           # Dashboard, RAM, Storage, Battery, Apps, Gaming, Analyzer, History, Settings, AI
    Resources/          # Info.plist, PrivacyInfo.xcprivacy
    Tests/              # XCTest unit tests
```

## Build on macOS (Xcode 15+)

```bash
cd ios
brew install xcodegen
xcodegen generate
open NuvoraBoost.xcodeproj
```

1. Select your Apple Development Team in **Signing & Capabilities**.
2. Choose an iPhone Simulator (iOS 16+) or physical iPhone.
3. Press **Cmd+R** to build & run, or **Cmd+U** to run unit tests.

## Privacy & Security

- Zero hardcoded Groq API keys. User-provided keys are stored in **iOS Keychain** (`kSecAttrAccessibleWhenUnlockedThisDeviceOnly`).
- Photos and videos are never scanned for deletion or sent to AI.
- Honest telemetry only — unavailable iOS metrics (e.g., third-party app caches, battery °C) are clearly labeled rather than fabricated.
