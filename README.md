# Groundwave

One tap. You fly at a city that stands on jelly. A tap slams you straight down, and the ground throws whatever is just ahead into the sky. The closer you dare to get, the higher it goes, and you shoot through underneath.

An Android game in Kotlin on [libGDX](https://libgdx.com), drawn with its own OpenGL ES 3 pipeline.

## Install

Download the newest `Groundwave-buildN.apk` from the `apk` branch on your phone, open it, and allow installs when Android asks. Every build is signed with the same key, so later ones install over the top and keep your best score.

Needs Android 8 or newer. The game asks for one permission, vibration, and never goes online.

## How it plays

- **Tap** just before a building. The closer the slam, the more of the city flies and the more it pays.
- **Arrows on the road** show from where a slam still throws the next building. Tap before them and the wave dies on the way. Bigger buildings have shorter arrows. **Too late** and you crash. A tap that comes a hair late still saves you, and is worth the most.
- **What you threw stays up** as long as your slams keep the ground awake when it lands. Every slam pays for everything that is in the air.
- **Buildings hit buildings.** A perfect slam fires one down the street. What it hits flies too, and can hit the next. It is all one collision after another, never a script, and every hit of a chain pays more than the last.
- **Fill the sky** and you are a giant: run through everything until you meet the boss tower, and rip it out. The closer you slam, the more it all pays. Then comes the next city, faster and stricter.
- **Three worlds**: a toy city, a reef at midnight, and a fever dream. Throwing buildings opens them.
- **There is no song.** Every slam starts a bar with a drum and a chord, and everything in the air plays a note of it.

## Where things are

| Path | What |
| --- | --- |
| `core/.../sim` | The rules, with no graphics: fixed 120 steps a second, one input. `Ground.kt` is a real wave equation. `Tuning.kt` holds every feel number. |
| `core/.../gfx` | Camera, splashes, confetti and the renderer. `Worlds.kt` holds the worlds: their houses, colours and hours of the day. |
| `core/.../audio` | One mixer that plays the music from your slams, note by note. |
| `assets/shaders` | All shaders. |
| `android`, `desktop` | The phone app, and the desktop bench. |
| `tools/make_audio.py` | Makes every sound from scratch. |

## Work on it

```
gradle :desktop:run                 # play on a computer, mouse or space bar
gradle :core:test                   # the rules, checked with bots
gradle :android:assembleRelease     # needs the Android SDK
```

`desktop` also has `Balance` (bots play and print how it went), `Fit` (thumbs that tap as early as real testers do), `Tour` (presses every button and saves each screen), `Shots` (saves real frames), `Ends` (the moment a run ends), `Hear` (records what a run sounds like), `Soak` (hours of wild tapping), `Icon` and `Cost` (what a frame costs).

The font is Lilita One, under the SIL Open Font License (`assets/fonts/OFL.txt`).
