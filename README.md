# Groundwave

One tap. The ground is a stretched, glowing skin. Slam into it, and the wave you made carries on, throws towers into the sky and clears your way. Slam its back to make it taller. Slam its front and you break it.

An Android game in Kotlin on [libGDX](https://libgdx.com), drawn with its own OpenGL ES 3 light pipeline. This is a first playable: one endless run, made to find out whether the slam and the ride are fun.

## Install

Download the newest `Groundwave-buildN.apk` from the `apk` branch on your phone, open it, and allow installs when Android asks. Every build is signed with the same key, so later ones install over the top and keep your best score.

Needs Android 8 or newer. The game asks for one permission, vibration, and never goes online.

## How it plays

- **Tap** in the air to slam straight down.
- **The ring** shows where you would land right now. **The gold field** is the back of the wave, the best place to hit. Tap when they meet.
- **Perfect** slams make the wave taller and throw you higher. Four in a row load a **tidal slam**.
- **Towers** carry a line: the height your wave has to reach to throw them. Blue means it will. Red means it won't, and a standing tower ends the run.
- **Mines** burst when you slam through them and end the run when you only touch them.
- **The skin** is tighter in some places than in others, so the wave speeds up and slows down and no two waits are the same.

## Where things are

| Path | What |
| --- | --- |
| `core/.../sim` | The rules, with no graphics: fixed 120 steps a second, one input. `Ground.kt` is a real wave equation. `Tuning.kt` holds every feel number. |
| `core/.../gfx` | Camera, sparks, broken pieces and the renderer. `Looks.kt` holds the five skies. |
| `core/.../audio` | One mixer: four music layers and effects in the same key. |
| `assets/shaders` | All shaders. |
| `android`, `desktop` | The phone app, and the desktop bench. |
| `tools/make_audio.py` | Makes every sound from scratch. |

## Work on it

```
gradle :desktop:run                 # play on a computer, mouse or space bar
gradle :core:test                   # the rules, checked with bots
gradle :android:assembleRelease     # needs the Android SDK
```

`desktop` also has `Balance` (bots play and print how it went), `Fair` (goes back to just before each death and looks for a way out), `Phase` (what a slam does to a passing wave, by where it lands), `Tour` (presses every button and saves each screen), `Shots` (saves real frames) and `Cost` (what a frame costs).

The font is Unbounded, under the SIL Open Font License (`assets/fonts/OFL.txt`).
