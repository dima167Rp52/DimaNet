# DimaNet Android

Native Android client for the existing DimaNet messenger server.

## Current status

- Native Java Android project (no WebView).
- Initial login screen and chat-list layout preview.
- Android app module configured for APK builds.
- Server API integration and offline SQLite cache are the next implementation steps.

## Build

The project is designed to build with Gradle and GitHub Actions. It does not require Android Studio on the developer's computer.

## Important architecture

- The existing Python DimaNet server remains the backend.
- The Android client will communicate with the server through its HTTP API.
- Contacts and message history will be cached in a local database on the device.
- Without internet, the app will show cached content; sending and receiving new messages and calls require a connection.
