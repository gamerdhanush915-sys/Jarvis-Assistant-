# Jarvis for Android
Shake your phone twice -> Jarvis listens -> it reads the screen and taps/types/scrolls to do what you said.

## Get the APK (no Android Studio needed)
1. Create a free GitHub account, make a new repository, upload everything in this folder (keep the .github folder).
2. Open the repository -> Actions -> "Build APK" -> Run workflow. Wait ~4 minutes.
3. Open the finished run -> Artifacts -> download Jarvis-APK, unzip, install app-debug.apk on your phone.
   (Or open this folder in Android Studio and press Run.)

## First-time setup in the app
Paste your Anthropic API key, tap Save, then do steps 1-4 on the screen. Allow all permission pop-ups.
On Android 13+ if Accessibility is greyed out: Settings -> Apps -> Jarvis -> ⋮ -> "Allow restricted settings", then retry.
Also set Jarvis to "Unrestricted" battery use so the shake listener is not killed.

## Examples
"Call Mom", "Set alarm for 6:30", "Open WhatsApp and message Rahul I'm late", "Turn on flashlight", "Take a screenshot", "Open YouTube and search lo-fi music".
