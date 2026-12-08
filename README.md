# मासिक नियोजन पत्रक (Mashik Niyojan Patrak)

Marathi monthly teaching planner Android app (**मासिक नियोजन पत्रक**) with real-time Firebase Firestore cloud sync, Google Sign-In profile management, and A4 Marathi PDF / CSV generation.

## Building an Installable APK via GitHub Actions

1. **Ensure `app/google-services.json` is available in GitHub:**
   - Download `app/google-services.json` from the AI Studio file explorer (or from Firebase Console project `gen-lang-client-0922199283` for package `com.aistudio.mashikniyojan.kmpqrz`).
   - Either add it to your repository at `app/google-services.json`, **or** base64-encode it and save it as a GitHub Repository Secret named `GOOGLE_SERVICES_JSON_BASE64`.
2. **Run the GitHub Actions Workflow:**
   - Open the **Actions** tab in your GitHub repository (`Build Android APK`).
   - Wait for the workflow to complete and download `Mashik-Niyojan-Patrak-APK` from **Artifacts**.
3. **Install on Any Android Mobile:**
   - Unzip the downloaded artifact, open the `.apk` file on your Android phone, and allow **Install unknown apps** if prompted.

## Firebase Sign-In Fingerprint Note
- If you build on GitHub without providing `DEBUG_KEYSTORE_BASE64` (from `debug.keystore.base64` in AI Studio), GitHub generates a fresh debug keystore. Copy the `SHA1` printed in the **Prepare Debug Keystore** workflow log and add it in **Firebase Console > Project Settings > Your Android App** (`com.aistudio.mashikniyojan.kmpqrz`) so Google Sign-In works on installed APKs.
- Alternatively, export an installable APK directly from the **AI Studio Settings** menu, which is already signed with the registered keystore.
