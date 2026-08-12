# Dynamic App Icon Showcase

A modern Android showcase application demonstrating how to dynamically change the app's launcher icon at runtime **without** triggering Android's abrupt app-kill behavior. 

Built with Jetpack Compose, Kotlin Coroutines, and WorkManager.

## 🚀 Features

- **Runtime Icon Switching**: Change the app icon instantly via a beautiful, interactive Jetpack Compose UI.
- **Graceful Transitions**: Bypasses the harsh Android 10+ process-kill limitation using a clever Activity Alias architecture. The app handles transitions gracefully without crashing or freezing.
- **Background Rotation**: Uses `WorkManager` to automatically cycle the app icon in the background (e.g., for seasonal events or time-of-day changes).
- **Persistent State**: Leverages Jetpack DataStore to remember the user's active icon choice across reboots and app updates.

## 🛠 How it Works

Android usually force-kills your app process when you disable an active launcher component using `PackageManager.setComponentEnabledSetting()`. 

To prevent this jarring user experience, this app relies on `<activity-alias>` declarations in the `AndroidManifest.xml`:
1. We define multiple aliases pointing to our `MainActivity`, but only the **Default** alias is `enabled="true"`.
2. When switching away from the default icon, we must disable it, which triggers a mandatory OS process kill. We intercept this in the UI to manually `finish()` the activity first, creating a seamless exit rather than a crash dialog.
3. For all subsequent switches between custom icons (which are set to `enabled="false"` in the manifest), we simply flip them using `STATE_DEFAULT` and `STATE_ENABLED`. Because we avoid explicitly using `STATE_DISABLED` on these, Android allows the icon to swap cleanly in the background without killing the app.

## 📱 Screenshots

## 📱 Screenshots

### Home Screen
<img src="https://github.com/user-attachments/assets/319d271b-13c9-477d-ba65-fde2bfff6d20" width="300" alt="Home Screen" />

---

### In-App Selection UI
<img src="https://github.com/user-attachments/assets/a89baffa-6ea6-4889-a2f1-9ce6f49a5866" width="300" alt="App Screen" />

## 💻 Tech Stack

- **UI**: Jetpack Compose (Material 3)
- **Background Tasks**: WorkManager
- **Local Storage**: Jetpack DataStore (Preferences)
- **Architecture**: Kotlin Coroutines & Flow

## 📝 License

This project is open-source and available under the MIT License. Feel free to copy the `IconManager.kt` utility into your own production apps!
