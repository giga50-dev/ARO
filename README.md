# ARO Android

Connected starter app for the Supabase project `aoaftzwmjtwferhsnehb`.

## Included
- Email/password registration.
- Six-digit email confirmation through Supabase Auth.
- Email/password sign-in and local session storage.
- Public video feed from `aro_videos`.
- Upload to the `aro-videos` Storage bucket.
- GitHub Actions workflow for building a debug APK.

## Important limits
- Upload currently rejects videos larger than 5 MB. This build does **not** transcode/compress videos yet.
- Feed entries open in the Android video player. In-app autoplay, likes, comments, follows, search and profile editing are not implemented yet.
- Configure Supabase Auth -> Email -> Confirm email and SMTP before testing confirmation codes.
- The embedded `sb_publishable_...` key is intended for client apps. Never put a Supabase `service_role` or secret key in Android.

## Build
Open this folder in Android Studio, or push it to GitHub and run the `Build ARO Android` workflow.
Download `ARO-debug-apk` from the workflow run artifacts.
