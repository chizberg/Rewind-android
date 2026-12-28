# Rewind Privacy Policy

**Effective date:** December 28, 2026

This policy covers the Rewind app for Android (package `com.chizberg.rewind`).

Rewind shows historic photos and paintings from PastVu on a map. It has no accounts, no ads, no analytics of our own and no advertising identifier. We do not sell data. The only server we run is the file host for the colorization models described below.

## What stays on your device

- **Your location.** If you allow location access, the app uses it to center the map on you. Android may give the app your precise or approximate location, depending on what you allow. The app does not send your coordinates to us or to anyone else. However, the map area around you does leave the device: see "Map area and your location" below.
- **Favorites and settings** are stored in the app's private storage on your device.
- **Colorization** runs entirely on your device. The photo being colorized is never uploaded.
- **Camera.** If you use the camera to compare then and now, the picture is processed on the device and is saved to your gallery only when you choose to save it.
- **Language detection** for the "Translate" button runs on the device (Google ML Kit, on-device model).

## Map area and your location

To show photos, the app sends PastVu the boundaries of the map area on screen. When the app first gets your location, and every time you tap the "my location" button, it moves the map to you. The button zooms in to about street level. The map area sent to PastVu is then centered on you, so PastVu can tell roughly where you are, down to a few hundred meters.

## What leaves your device, and where it goes

All of these connections are encrypted (HTTPS).

| Recipient | What is sent | Why |
|---|---|---|
| **PastVu** (api.pastvu.com, img.pastvu.com) | The map area currently on screen (its boundaries, zoom level and chosen years), the ID of a photo you open, and standard network information such as your IP address | To load photos, paintings and their descriptions |
| **Google Maps Platform**: Maps SDK for Android | Map requests and, per Google, device and SDK information, crash data, a pseudonymous SDK identifier, your IP address and map interaction events | To show the map |
| **Google Maps Platform**: Places SDK | The text you type into search | To suggest places and move the map to the one you pick |
| **Google Maps Platform**: Street View | The coordinates of the historic photo you are comparing (not your location) | To check whether a panorama exists there and to show it |
| **Google Cloud Translation** | The title and description of the photo you asked to translate, the target language, and the app's package name and signing certificate fingerprint (used by Google to verify the API key) | To translate the description |
| **Google Play** (in-app review) | If you choose to rate the app from the prompt, your rating and review go to Google Play | To leave a review |
| **Google ML Kit** | Google's SDK may send usage and diagnostic information to Google | Diagnostics of the SDK |
| **Our model host** (Cloudflare Workers) | A request to download a colorization model, with standard network information such as your IP address | To download the model |

Google processes the data it receives under the [Google Privacy Policy](https://policies.google.com/privacy). PastVu processes requests under its own rules: https://docs.pastvu.com/en/rules.

**Model host logs.** The model host keeps a log of each request on Cloudflare: the address and method of the request, its headers, and some network details Cloudflare adds to it. The headers can include your IP address and the app's user agent. The log does not contain your location, favorites or photos. Cloudflare keeps these logs for seven days. We use them only to keep the model downloads working.

## When you choose to leave the app

Some actions hand data to another app that you pick: sharing a photo (the system share sheet), building a route to a photo's location in a maps app, writing to us by email, or opening a link in your browser. What that app does is governed by its own policy.

## Backup

Android may include the app's local data (favorites and settings) in your device backup to your Google account, if backup is turned on in your device settings. We have no access to that backup.

## Children

Rewind is not directed at children under 13 and does not knowingly collect personal information from them.

## Data retention and deletion

We have no accounts and keep no data about you, except the model host logs described above, which are deleted after seven days. To remove local data, clear the app's storage or uninstall the app. Data that Google or PastVu receive is kept under their policies linked above.

## Changes

If this policy changes, the updated version will be posted at the same address with a new effective date.

## Contact

a.chizberg@proton.me
