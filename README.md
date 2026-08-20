# Display Cast

An Android app for getting your phone screen onto a bigger screen — a TV, a monitor, or a PC.

## Casting modes

**Cast to Browser** (works on any phone)
The phone captures its screen, encodes it to JPEG frames, and serves them over the local network as
Motion JPEG. Anything with a browser — a PC, a smart TV, a tablet — opens the address the app shows
and watches. Nothing to install on the receiving device.

**Mirror to Display** (needs hardware support)
If Android has already connected an external display, the app draws onto it directly via
`Presentation`. That covers a wired HDMI/USB-C monitor *on phones whose USB-C port supports
DisplayPort Alt Mode*, and Miracast screens paired through system Cast settings.

> Most Android phones do **not** support DisplayPort Alt Mode — their USB-C port carries data and
> power only. On those phones no app can produce a wired video signal, so Cast to Browser is the
> path that works.

## How it fits together

```
                    MediaProjection (user consent)
                              |
              +---------------+---------------+
              |                               |
        VirtualDisplay                  VirtualDisplay
              |                               |
      MirrorPresentation              ImageReader -> JPEG
              |                               |
      external Display              MjpegStreamServer (HTTP)
                                              |
                                     browser on PC / TV
```

Both modes are driven by `ScreenMirrorService`, a foreground service — Android does not permit
screen capture from the background.

### Key types

| Type | Role |
| --- | --- |
| `DisplayAdapterRepository` | External displays the OS has connected, classified wired vs wireless |
| `DisplayAdapterDataSource` | `DisplayManager` + `MediaRouter`, the public-API way to tell Miracast from cable |
| `ScreenMirrorService` | Owns every capture session, in either mode |
| `ScreenFrameSource` | `MediaProjection` → `VirtualDisplay` → `ImageReader` → JPEG frames |
| `MjpegStreamServer` | Embedded HTTP server; serves the receiver page and the MJPEG stream |
| `FrameBroadcaster` | Fans the newest frame out to connected clients, conflating for slow ones |

There is no public Android API to ask a `Display` how it is physically connected — the
`Display.getType()` constants are hidden system APIs. Wireless displays are instead identified by
being claimed by a `MediaRouter` route, which is the supported signal.

## Building

Build locally — there is deliberately no CI workflow in this repo, so nothing is built on
GitHub's runners.

```bash
./gradlew assembleDebug        # macOS / Linux
gradlew.bat assembleDebug      # Windows
```

Requires JDK 17 and the Android SDK (both come with Android Studio). The APK lands at
`app/build/outputs/apk/debug/app-debug.apk`.

For a signed release build, copy `keystore.properties.example` to `keystore.properties` and fill it
in, or set the equivalent `KEYSTORE_*` environment variables. Without either, `assembleRelease`
still produces an unsigned APK.

## Not built yet

The home screen shows tiles for **Cast Media**, **TV Remote** and **Cast Web**. They are rendered
dimmed and are not clickable — placeholders for planned work, not broken features.
