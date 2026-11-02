# Dash Log

Personal Android app for tracking DoorDash dashes.

- **Start a dash:** enter your starting mileage (pre-filled with your last ending mileage).
- **End a dash:** enter ending mileage and cash out amount.
- A live timer counts up while a dash is running. It is based on the saved start time, so it stays correct if you close the app.
- History shows each dash (date, miles, time, cash out) plus totals: dashes, miles, time, cash out, $/mile and $/hour.
- **Export CSV** (History header) opens a save-file picker so you can put the file in Downloads, Google Drive, etc. Columns: date, start/end time, start/end miles, miles, hours, cash out, per mile, per hour.
- Data is stored on the phone only (no account, no internet permission).

## Get the APK

### Option A: Android Studio (easiest)
1. Install Android Studio and choose **Open** on this folder. Let Gradle sync finish.
2. **Build > Build Bundle(s) / APK(s) > Build APK(s)**.
3. The APK is at `app/build/outputs/apk/debug/app-debug.apk`.

### Option B: GitHub Actions (no install)
1. Create a private GitHub repo and push this folder to it.
2. Open the **Actions** tab > **Build APK** run > download the `dashlog-debug-apk` artifact (a zip containing `app-debug.apk`).

## Install on your phone
Copy `app-debug.apk` to the phone, open it, and allow "Install unknown apps" for your file manager or browser when prompted.
