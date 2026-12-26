# ARO

Android prototype for a short-video app.

## Build
The GitHub Actions workflow builds a debug APK on every push to `main` or `master`.
You can also run it manually from the Actions tab with **Build ARO Android APK**.

## Current prototype
- Dark ARO interface
- Bottom navigation
- Pick a video from the device
- Play the selected video with AndroidX Media3

## Not implemented yet
- User accounts and profiles stored on a server
- Uploading videos to cloud storage
- Feed, likes, comments, follows and search backend
- Automatic video compression with a strict 5 MB output limit

The 5 MB compression requirement needs a dedicated transcoding step. This starter does not claim to compress files yet.
