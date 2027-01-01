# How a laggy TV became a music visualizer

I did not set out to build a music visualizer. I set out to make my TV stop lagging.

## 1. "It is lagging very much"

On New Year's Day 2027 I asked Claude Code to get on my Wi-Fi, find my Xiaomi TV and help me work out why it was so slow.

The easy suspect was the Wi-Fi. It wasn't the Wi-Fi. The TV answered quickly, with an excellent signal. The trouble was inside: an Android 9 TV with 2 GB of memory and an entry-level graphics chip, trying to start seven streaming apps every time it was switched on. A minute after startup the processor was about 78% busy. Two minutes later it was down to 17%.

So we connected over `adb`, Android's debugging tool, and cleaned house:

- cleared the app caches
- halved the menu animations
- turned off the TV's second home screen
- removed eight apps nobody was using

Available memory went from 467 MB to 673 MB straight after the first three changes. Free storage went from 886 MB to about 1.5 GB once the apps were gone. The TV felt much better.

That should have been the end of it.

## 2. "Let's have some fun"

Before signing off, I was told to switch USB debugging off. I left it on.

I had briefly wondered whether we could write our own operating system for the TV. (Realistically, no. Drivers, locked startup, streaming certification.) But with debugging still on, a laptop could do everything the remote could: pause a video, set the volume, type into search boxes.

It was not always graceful. Getting a Harry Potter episode to play in English took several attempts. Partway through, the TV stopped trusting the laptop, and by the time we reconnected it was playing Batman.

## 3. The screensaver

Then the thing that actually started this project: my TV kept jumping to its screensaver after what felt like no time at all.

There was no fault. The timer was set to **five minutes** from the last button press, and music didn't count as activity. Spotify could be playing and the screensaver would still take over.

We raised it to 30 minutes. Problem solved, again.

But I was now looking at a screensaver that came on while music was playing and had nothing to do with the music. So I asked: could it be a visualizer instead? One that reacts to the song, and changes with the genre?

## 4. Would the TV even let us listen?

Everything depended on one question: can an app on this TV hear what Spotify is playing? Some TVs don't allow it.

The first build was just a row of coloured bars. With music playing it read a steady signal of about -14 dB. Paused, it read -96 dB, which is silence. It worked, at 60 frames per second.

It also taught us something about testing on a TV people are using. Waking the screen made a video app resume in the background, which stopped my music. The first set of readings turned out to be mostly Harry Potter.

## 5. The neon tunnel

The first real look was a neon tunnel. Every ring takes the shape of the sound at the moment it appears, then flies towards you.

![Neon tunnel](docs/looks/tunnel.png)

It ran at a steady 60 frames per second on a chip that struggles with its own home screen. The trick was to draw glowing outlines instead of running heavy effects on every pixel, and to draw at 720p and let the TV scale it up.

Then came genres. The app reads the title and artist from Spotify, looks up the genre, and picks a look to match: gold rings for hip-hop, red and white waves for rock, ribbons for pop, drifting lights for chill.

## 6. "Will it go all crazy when the beat drops?"

Not really, was the honest answer. It adjusted itself to the volume so quiet songs still looked lively, and that flattened exactly the moment I wanted.

My reply was "YES DO IT".

Drop mode watches for the bass going missing while the music carries on. The tunnel tightens and the colour drains out. When the bass slams back in: shockwaves, sparks, warp speed.

| Build-up | Drop |
|---|---|
| ![Build-up](docs/looks/build-up.png) | ![Drop](docs/looks/drop.png) |

It was tested against simulated songs first, including ones designed to fool it, such as a one-bar pause or stopping and restarting the music. The first drop it caught in a real song was during Polyphia's "Playing God".

That song found a bug, too. Spotify listed the artist of that track as "Playing God", so the app matched a completely different act. Fixed.

## 7. Fifteen looks later

I asked for more themes, and it grew to 15 looks and 7 colour themes: an eighties sunset, a city skyline, a spinning record, a plasma globe, a marigold mandala for Bollywood, northern lights, rain on water.

The whole app is about 37 KB.

So: I wanted my TV to do less, and ended up giving it something new to do.

---

*Built on 1 and 2 January 2027 in one long conversation with [Claude Code](https://claude.com/claude-code). The ideas, the taste and the complaints were mine. Claude wrote the code and tested it on the TV, and drafted this story from that conversation.*
