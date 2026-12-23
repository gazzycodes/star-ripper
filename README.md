# Star Ripper

One thumb. Hold to swing around a star, let go to fling. Fall close and fast and the star tears apart into your tail. Eat enough and you collapse into a black hole that bends the whole screen. Every run ends as a light painting of the path you flew.

An Android game in Kotlin on [libGDX](https://libgdx.com), drawn with its own OpenGL ES 3 light pipeline.

## Install

Download the newest `StarRipper-buildN.apk` from the [apk branch](https://github.com/gazzycodes/star-ripper/tree/apk) on your phone, open it, and allow installs when Android asks. Every build is signed with the same key, so later ones install over the top and keep your scores.

Needs Android 8 or newer. The game asks for one permission, vibration, and never goes online.

## How it plays

- **Swing:** a press grabs the star with the dashed ring. You fall inward and speed up for as long as you hold.
- **Rip:** inside about a ship's length of the surface the star pours into you. It shrinks as you fall, so a star your size is a race you win. A bigger one needs a second pass.
- **Fling:** let go and you leave along the dots. Letting go right at the surface is a **skim**, worth extra.
- **Chain:** each star ripped soon after the last raises the multiplier.
- **Hunger:** you lose mass all the time, faster the bigger you are and the longer you last. That is the clock.
- **Black hole:** at 46 mass. Small stars are eaten on touch, and a hit costs half your mass and not your life.
- **Giant:** after 14 stars one wakes. Tear it apart over a few passes to reach the next galaxy.

## Where things are

| Path | What |
| --- | --- |
| `core/.../sim` | The rules, with no graphics: fixed 120 steps a second, one input. `Tuning.kt` holds every feel number, `Galaxy.kt` holds the galaxies as data. |
| `core/.../gfx` | Camera, matter, shock waves, and the renderer. `Painting.kt` makes the end-of-run picture. |
| `core/.../audio` | One mixer: four music layers, effects in key, and the live ripping sound. |
| `assets/shaders` | All shaders. `lens.frag` marches light around the black hole. |
| `android`, `desktop` | The phone app, and the desktop bench. |
| `tools/make_audio.py` | Makes every sound from scratch. |

## Work on it

```
gradle :desktop:run                 # play on a computer, mouse or space bar
gradle :core:test                   # the rules, checked with bots
gradle :android:assembleRelease     # needs the Android SDK
```

`desktop` also has `Balance` (bots play hundreds of runs and print how they went), and `Tour`, `Moments` and `Shots`, which save real frames so the picture can be judged without a phone.

## Smoothness

The frame-rate guard measures real screen time and may lower only the sharpness of the light picture, then settle for a steady 60. It never drops an effect. Settings has a frame-rate readout. Pause and finished result screens stop drawing altogether.

The font is Unbounded, under the SIL Open Font License (`assets/fonts/OFL.txt`).
