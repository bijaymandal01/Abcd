# Build Nova APK in GitHub Actions (cloud)

This project now includes `.github/workflows/android-build.yml`.

## Build steps
1. Create a GitHub repository and upload/commit the contents of this project ZIP (extract it first).
2. Open the repository's **Actions** tab.
3. Select **Nova Android APK Build** and click **Run workflow** (or push to main/master).
4. Wait for the build job to finish.
5. Open the completed run and download the **Nova-APKs** artifact.
6. Extract the artifact. Install `app-debug.apk` first for testing. The release APK is also built and uses the project's debug signing configuration for sideloading.

## Build caveats
- This workflow attempts a real Android build on GitHub's hosted runner; it is not a claim that the build already passed.
- The app's Android device behaviour, permissions, Vosk model availability and online retrieval remain unverified until installed and tested.
- Do not use the debug-signed release APK for store publication.
