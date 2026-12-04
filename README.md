# CARV for Android

Premium in-car companion: dashboard, WebView browser, external-display mirroring, parked entertainment, device diagnostics and an Android Auto status screen. Kotlin + Jetpack Compose, MVVM, no private APIs.

## Build & run
Requires Android Studio (JBR 17+) and SDK 36.
```
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
./gradlew :app:testDebugUnitTest      # unit tests
./gradlew :app:assembleDebug          # APK in app/build/outputs/apk/debug
./gradlew :app:connectedDebugAndroidTest   # UI test (device/emulator)
./gradlew :app:bundleRelease          # Play bundle (configure signing first)
```
minSdk 29 (Android 10), targetSdk 36.

## iOS → Android mapping (what is honestly supported)
| iOS spec | Android implementation |
|---|---|
| ReplayKit/AirPlay/external display | MediaProjection + VirtualDisplay + `Presentation` on presentation displays (USB-C/HDMI/Miracast); system Cast settings for wireless |
| CarPlay framework | Car App Library (`CarvMirrorCarAppService`) – single "CARV" car app that mirrors the phone screen |
| CarPlay video when parked | **Not available on Android Auto.** Video plays on the phone/mirrored display and pauses while a car is connected (setting) |
| WKWebView | WebView: tabs, bookmarks, history, private tabs (WebView Profiles when supported), desktop mode, find, reader, zoom, downloads, fullscreen video |
| AVKit | Media3 ExoPlayer with resume, volume, landscape |

## Key limits
- Android Auto does not allow browsers, video, or arbitrary screen mirroring; CARV doesn't try. The car screen needs a Play-approved category (manifest uses IOT as a placeholder – choose the one Google approves for you).
- Mirroring needs fresh user consent each time; DRM content is black. Keep CARV open while mirroring.
- Private tabs without WebView Profile support only avoid history/cache/form data; cookies may be shared.
- HTTP is upgraded to HTTPS; certificate errors are blocked.
- Cast-device discovery isn't built in (would need the Google Cast SDK); the system Cast sheet is used instead.

## Not yet verified
Built and unit-tested only. Needs on-device testing with a real external display and Android Auto (Desktop Head Unit) before release.
