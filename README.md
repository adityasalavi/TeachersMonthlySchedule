# मासिक नियोजन पत्रक (Mashik Niyojan Patrak)

Marathi monthly teaching planner Android app (**मासिक नियोजन पत्रक**) with real-time Firebase Firestore cloud sync, Google Sign-In profile management, and A4 Marathi PDF / CSV generation.

## Building an Installable APK via GitHub Actions

1. **Add `GOOGLE_SERVICES_JSON` to GitHub Secrets (recommended):**
   - Open `app/google-services.json` in AI Studio and copy its JSON contents.
   - In your GitHub repository, go to **Settings > Secrets and variables > Actions > New repository secret**, name it `GOOGLE_SERVICES_JSON`, and paste the JSON (alternatively, commit `app/google-services.json` or use `GOOGLE_SERVICES_JSON_BASE64`).
2. **Run the GitHub Actions Workflow:**
   - Open the **Actions** tab in your GitHub repository (`Build Android APK`).
   - Once complete, download `Mashik-Niyojan-Patrak-APK` from **Artifacts**.
3. **Install on Any Android Mobile:**
   - Unzip the downloaded artifact, open the `.apk` file on your Android phone, and allow **Install unknown apps** if prompted.

## Firebase Sign-In Fingerprint Note
- If you build on GitHub without `DEBUG_KEYSTORE_BASE64` (from `debug.keystore.base64` in AI Studio), copy the `SHA1` printed in the **Prepare Debug Keystore** step log and add it in **Firebase Console > Project Settings > Your Android App** (`com.aistudio.mashikniyojan.kmpqrz`) so Google Sign-In works on installed APKs.
- Alternatively, export an APK directly from the **AI Studio Settings** menu, which is already signed with the registered keystore.
