# Neon TV Visualizer

A music-reactive screensaver for Android TV. It listens to whatever the TV is playing, picks a look to suit the genre, and goes wild when the beat drops.

It runs at about 60 frames per second on a budget TV with 2 GB of memory, and the app is about 37 KB.

**It started as an attempt to fix a laggy TV. [Read the story](STORY.md).**

> **Flashing lights:** this app flashes and pulses with the music. Bright beat flashes are limited to fewer than three a second, but it is not suitable for anyone sensitive to flashing lights.

## Looks

| | | |
|---|---|---|
| ![](docs/looks/tunnel.png) Tunnel | ![](docs/looks/stars.png) Stars | ![](docs/looks/sunset.png) Sunset |
| ![](docs/looks/kaleido.png) Kaleidoscope | ![](docs/looks/speaker.png) Speaker | ![](docs/looks/skyline.png) Skyline |
| ![](docs/looks/vinyl.png) Vinyl | ![](docs/looks/waves.png) Waves | ![](docs/looks/fire.png) Fire |
| ![](docs/looks/plasma.png) Plasma | ![](docs/looks/ribbons.png) Ribbons | ![](docs/looks/mandala.png) Mandala |
| ![](docs/looks/aurora.png) Aurora | ![](docs/looks/rain.png) Rain | ![](docs/looks/lights.png) Lights |

Seven colour themes: Original, Ocean, Ember, Candy, Forest, Gold and Ice.

| Music | Looks |
|---|---|
| Electronic | Tunnel, Stars, Sunset, Kaleidoscope, Plasma |
| Hip-hop | Speaker, Skyline, Vinyl |
| Rock, metal | Waves, Fire, Plasma |
| Pop | Ribbons, Kaleidoscope, Sunset, Skyline |
| Bollywood, Indian | Mandala, Ribbons, Kaleidoscope |
| Soul, funk | Vinyl, Ribbons, Lights |
| Jazz, classical, lo-fi | Lights, Aurora, Rain |

Each new song takes the next look for its genre. Long songs change about every 90 seconds, but never during a build-up or a drop.

## Install

You need a TV running Android 9 or later, and a computer with `adb`, Java 17 and the Android SDK build tools and a platform. The scripts run on macOS and should run on Linux.

1. On the TV, open **Settings → About**, press OK on **Build** seven times, then turn on **USB debugging** in **Developer options**.
2. Find the TV's IP address in its network settings.
3. Run the installer, and choose **Allow** when the TV asks:

   ```sh
   sh install.sh <TV IP address>
   ```

To go back to your old screensaver and remove the app:

```sh
sh install.sh <TV IP address> undo
```

Keep debugging to a network you trust, and turn it off when you're done. The visualizer keeps working without it.

## Use

It starts as the normal screensaver. Any button closes it.

To choose for yourself, open **Music Visualiser** from the TV's apps:

| Button | Does |
|---|---|
| Left / Right | Change the look |
| Up / Down | Change the colours |
| OK | Back to automatic |

## Privacy

| Permission | Why |
|---|---|
| Record audio | Android requires it to read the TV's sound output. Nothing is recorded, saved or sent. |
| Notification access | Android requires it to see the current song. Notifications are ignored. |
| Internet | Looks up the genre. |

Only songs playing in **Spotify** are looked up. The title and artist go to Apple's public iTunes Search API, and the answer is saved on the TV. Nothing is sent about what you play in other apps; for those, the look is chosen from the sound.

## How it works

- **Sound:** Android's `Visualizer` reads the TV's mixed output. It's split into 16 bands, each scaled to its own recent peak so quiet treble still shows.
- **Drops:** [`DropDetector`](src/com/tvvis/neon/DropDetector.java) compares real loudness with the loudest the song has been lately. Bass missing for 2.5 seconds or more while the music carries on, then slamming back, is a drop.
- **Graphics:** OpenGL ES 2, drawn at 720p and scaled up. Glows are thin strips with soft edges, which is far cheaper than blurring.
- **No dependencies**, and no Gradle: plain Java and the SDK's own tools.

| File | Job |
|---|---|
| [`NeonView`](src/com/tvvis/neon/NeonView.java) | Draws every look and chooses between them |
| [`AudioLevels`](src/com/tvvis/neon/AudioLevels.java) | Sound levels and beats |
| [`DropDetector`](src/com/tvvis/neon/DropDetector.java) | Build-ups and drops |
| [`Songs`](src/com/tvvis/neon/Songs.java) | Current song and its genre |
| [`Style`](src/com/tvvis/neon/Style.java), [`Theme`](src/com/tvvis/neon/Theme.java) | Genres to looks, and colours |

```sh
sh build.sh   # makes build/neon.apk
sh test.sh    # drop detection tests, no TV needed
```

To try one look with a simulated build-up and drop:

```sh
adb shell am start -S -n com.tvvis.neon/.MainActivity --es look TUNNEL --ez demo true
```

## Limits

- Tested on one TV only: a Xiaomi MiTV-AXSO1 (Mali-450 graphics, Android 9). Some TVs don't let apps read another app's sound; on those it won't react.
- Genres come from Apple's catalogue and are sometimes surprising.
- Only the Tunnel, Stars, Sunset, Kaleidoscope, Speaker, Skyline, Mandala, Fire and Plasma looks respond to drops. Ribbons, Waves, Vinyl, Aurora, Rain and Lights mostly just follow the music.
- Drop detection is tuned mostly on simulated music. It will miss some and may misfire.
