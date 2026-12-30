<div align="center">
<img width="1200" height="475" alt="GHBanner" src="https://ai.google.dev/static/site-assets/images/share-ais-513315318.png" />
</div>

# Run and deploy your AI Studio app

This contains everything you need to run your app locally.

View your app in AI Studio: https://ai.studio/apps/db111173-d436-4414-9744-67643787dcf7

## Run Locally

**Prerequisites:**  [Android Studio](https://developer.android.com/studio)


1. Open Android Studio
2. Select **Open** and choose the directory containing this project
3. Allow Android Studio to fix any incompatibilities as it imports the project.
4. Create a file named `.env` in the project directory and set `GEMINI_API_KEY` in that file to your Gemini API key (see `.env.example` for an example)
5. Remove this line from the app's `build.gradle.kts` file: `signingConfig = signingConfigs.getByName("debugConfig")`
6. Run the app on an emulator or physical device

## Command-line build

The project includes a Gradle 9.3.1 bootstrap compatible with Android Gradle Plugin 9.1.1. It downloads and verifies Gradle's official wrapper runtime on the first run, then verifies the Gradle distribution before use.

On Windows:

```powershell
.\gradlew.bat assembleDebug
```

On macOS or Linux:

```sh
chmod +x gradlew
./gradlew assembleDebug
```

Use JDK 17 or newer to run the Android Gradle Plugin.

## Backend connection

The Android app uses the Spring Boot API as the shared source of truth and asks for the server username and password at sign-in. Credentials are encrypted with Android Keystore and cleared when the user signs out. The default debug URL is `http://10.0.2.2:8080/`, which reaches the development computer from an Android emulator.

For a physical device during local development, connect the phone and computer to the same network, then pass the computer's private LAN address when building, for example:

```powershell
.\gradlew.bat -PbackendBaseUrl=http://192.168.1.20:8080/ assembleDebug
```

Replace `192.168.1.20` with the computer's actual LAN address. Start the backend and allow inbound port 8080 through the development computer's firewall. Debug builds permit HTTP only for local/private development addresses. For a public server, configure HTTPS and provide its URL to a release build with `-PbackendReleaseBaseUrl=https://your-server/`; public HTTP is rejected by the app.

The backend is the shared source of truth for products, stock changes, and billing. Room provides the UI cache and refreshes from the server at startup and every 30 seconds. Existing local products are uploaded once when the server has no products. Older completed bills remain on this device as local history and are not migrated to the server; old open bills are not migrated. Online connectivity is required for writes; offline changes are not queued. Configure the backend's `APP_AUTH_USERNAME` and `APP_AUTH_PASSWORD` before starting it. This initial setup uses one shared administrator login.
