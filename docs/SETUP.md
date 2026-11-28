# Setup

## Build

Requirements: JDK 17 and the Android SDK (platform 36). The speech engine (whisper.cpp)
is compiled with the NDK and CMake the first time you build.

```sh
./gradlew assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest      # unit tests
./gradlew lintDebug
```

## Google Drive backup

Backups go to the hidden app folder of the user's own Google Drive (`appDataFolder`, scope
`https://www.googleapis.com/auth/drive.appdata`). The app can see only the files it creates
there. Google requires every app that asks for Drive access to be registered in a Google
Cloud project. Without that, Google's sign-in screen fails before any backup can start.

Do this once for each signing key you build with (debug and release):

1. **Create or pick a project** at <https://console.cloud.google.com/>.
2. **Turn on the Google Drive API.** Open
   <https://console.cloud.google.com/apis/library/drive.googleapis.com> and click **Enable**.
3. **Set up the consent screen** at <https://console.cloud.google.com/auth/overview>:
   - Enter an app name and a support email.
   - Set **Audience** to *External*.
   - While the app is in *Testing*, add every Google account that will connect under
     **Test users**. Accounts that aren't on the list get "Access blocked".
   - Under **Data access**, add the scope `.../auth/drive.appdata`.
4. **Create an Android OAuth client** at
   <https://console.cloud.google.com/apis/credentials>. Choose **Create credentials →
   OAuth client ID → Android**, then enter:
   - Package name: `com.willneedthis.app`
   - SHA-1 certificate fingerprint: the fingerprint of the key that signed the APK (see below).
5. Wait a few minutes, then open **Settings → Cloud backup → Connect Google Drive** in the app.

No client ID or secret goes into the app. Google matches the installed app by its package
name and signing certificate.

### Finding the SHA-1

The app shows the package name and SHA-1 of the build you have installed, with copy buttons.
Tap **Setup help** under the Connect Google Drive button in Settings. You can also read the SHA-1 from the keystore:

```sh
# Debug builds (Android Studio's default debug key)
keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey -storepass android -keypass android
# Windows: -keystore "%USERPROFILE%\.android\debug.keystore"

# Or, for every variant:
./gradlew signingReport
```

Builds signed with a different key need their own Android OAuth client: your release key, or
Google Play's app-signing key (Play Console → Test and release → App integrity).

### When it doesn't work

The app turns Google's errors into these messages:

| What the app says | Cause | Fix |
| --- | --- | --- |
| "Google sign-in isn't set up for this build of the app" | Google returned `DEVELOPER_ERROR`: no Android OAuth client matches this package name and SHA-1. | Do step 4 with the SHA-1 from Setup help, then wait a few minutes. |
| "Access blocked" (on Google's screen) | The account isn't a test user. | Add it under Test users (step 3). |
| "The Google Drive API is turned off" | The API isn't enabled in the project that owns the OAuth client. | Do step 2, wait a minute, then try again. |
| "Drive access wasn't allowed" | The Drive permission was left unchecked on the consent screen. | Reconnect and allow it. |
| "Your Google Drive is full" | No storage left in the account. | Free up space, then back up again. |

A failed backup stays visible under **Settings → Cloud backup**, with the reason and a fix
button, and the sync badge on the Vault shows the failure. Network errors and Drive's rate limits are
retried automatically.
