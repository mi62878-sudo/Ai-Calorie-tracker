# Build the APK for free (no computer setup needed)

1. Create a free GitHub account and a new repository (public or private).
2. Upload the contents of this folder (the files inside calorie-android, not the folder itself) to the repository. You can drag and drop files on the GitHub website.
3. Open the repository's **Actions** tab and wait for "Build APK" to finish (about 5 to 10 minutes).
4. Click the finished run, scroll to **Artifacts**, and download `calorie-tracker-apk`.
5. Unzip it to get `app-debug.apk`, copy it to your Android phone, and open it. Allow installs from your file manager if asked.

Before building, set your backend URL in `www/index.html` (replace YOUR-BACKEND-URL). Without it, manual entry works but photo scans will fail.

This is a debug APK for testing and sharing. Google Play requires a signed release .aab, which is a later step.
