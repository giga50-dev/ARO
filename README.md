# ARO Android source

Android project: Kotlin, Jetpack Compose, Media3, Supabase REST.

## Backend
Configured for Supabase project `aoaftzwmjtwferhsnehb`.
The project needs the existing ARO tables and public storage bucket `aro-videos`.
Never add a Supabase service-role key to this app.

## Build
Open this folder in Android Studio or push it to GitHub and run Actions.
Artifact: `ARO-debug-apk`.

## Important limitations
This is a functional development baseline, not a release-certified TikTok clone.
The feed plays videos full-screen and vertically, signup/OTP/login and upload are wired to Supabase.
The current UI still needs QA and feature completion. Like/comment/follow controls and profile screens are not wired in this baseline.
The compressor attempts an H.264 export using an estimated duration. The current picker integration uses a conservative fixed duration estimate, so the 5 MB limit is checked after export and cannot be guaranteed for every source. Test on-device before publishing.
The first profile row must exist for profile username display. Create it after signup in a production onboarding flow.
For public release, add privacy policy, moderation/reporting, age-appropriate safety controls, error telemetry, signing configuration, and test on multiple Android devices.
