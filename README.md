# Star Ripper

One thumb. Hold to swing around a star, let go to fling. Fall close and fast and the star tears apart into your tail. Eat enough and you collapse into a black hole that bends the whole screen. Every run ends as a light painting of the path you flew.

An Android game in Kotlin on [libGDX](https://libgdx.com), drawn with its own OpenGL ES 3 light pipeline.

## Install

Download the newest `StarRipper-buildN.apk` from the [apk branch](https://github.com/gazzycodes/star-ripper/tree/apk) on your phone, open it, and allow installs when Android asks. Every build is signed with the same key, so later ones install over the top and keep your scores.

Needs Android 8 or newer. The game asks for one permission, vibration, and never goes online.

## How it plays

- **Swing:** a press grabs the marked star. You fall inward and speed up for as long as you hold.
- **Rip:** a star with a dashed white ring breaks if you just hold on. It can't hurt you.
- **Let go in time:** armored stars and giants have an orange ring. Hold and you dive; a ring closes on you, white, orange, then red. Let go before the rings meet. The later you dare, the bigger the piece you tear off: good, great, perfect.
- **Fling:** let go and you leave along the dots.
- **Chain:** each star ripped soon after the last raises the multiplier.
- **Danger:** a level you always see. It climbs while you fly, and every step adds something to the sky: a hunter, drifting stars, armored pairs, stars that burn out, a serpent, comets, a second hunter. Points climb with it.
- **Hunters:** they circle you, show the line of their lunge, then go. Burst a star beside one, let it crash into a star, or fly into it in the moment after its lunge, when it lies open inside a blue ring.
- **The serpent:** from danger 6. It swims along the path you flew and gains on you. Every star you break throws it back, and where you swing a full circle into its body, you cut it.
- **Three signs:** red with an arrow down means a touch cost you mass, gold with an arrow up means you hurt it, a pale blue ring means nothing happened. Every touch in the game shows one of them, and nobody needs to see the colours to tell them apart.
- **Second wind:** when crashes have left you small, the next three stars feed you double. Once in each galaxy.
- **Burning stars:** red heat grows until it fills a toothed circle, and seconds count down on the star. Hold it and the clock stops: rip it, or get out of the circle.
- **Hunger:** you lose mass all the time. A perfect release stops it for a few seconds.
- **Crashes:** a crash halves you, or takes about a third once you are a black hole. The mark on the mass bar shows where the next one ends the run.
- **Black hole:** at 46 mass. Small stars are eaten on touch.
- **Giants:** one guards the way out of every galaxy, in 5 to 10 layers, and each fights in its own way. Break them all, choose one of three powers, then choose your way on: quiet, or wild with an extra twist, more points and two powers from its giant.
- **Galaxies:** Emberveil, Twinfall (twin stars), Pulse Deep (pulsars that fire beams), Frostwake (comets), Hollow Sea (rogue holes) and Ghostlight (stars that fade). Beating the sixth giant finishes the journey and opens hard mode. Behind the map no two journeys are alike: every run finds skies of its own, with two dangers at once, a giant that fights in two ways, a law of their own and new colours.
- **Journey map:** where you have been and what comes next. Start from any galaxy you reached, with a power or more for the giants you skip.
- **Rare events:** a rain of sparks, a golden star with a power inside, an eclipse, a wormhole.
- **Records:** the best of everything one flight can show, your last twelve flights, and your fastest win over each giant.
- **What stays:** missions that never run out (swap one you don't like after each run), a rank that adds new powers to the gifts of giants, and tail looks. Everything is earned by playing and kept on the phone.
- **The week:** one big goal, a new one from Monday on. It stays until it is done, however many weeks that takes, and every finished one lights a star in a picture that never goes out.
- **Daily sky:** one map a day, the same for everyone, made from the date. No server, and missing a day costs nothing.
- **Fair:** whatever can hurt you is on the screen before it does. Something you are about to fly into lights up red, and so do the dots when letting go now would fling you into something.
- **Learning:** a playable tutorial that starts by itself the first time. After that the sky stands still the first time you ever meet something, says in a line or two what to do, and waits for your tap. The guide knows every star, danger, giant and power, and has a safe practice sky for each one.
- **Your last moment:** after a crash that ends a run you see it again in slow motion and without colour, with whatever hit you marked. PLAY AGAIN works right through it.

## Where things are

| Path | What |
| --- | --- |
| `core/.../sim` | The rules, with no graphics: fixed 120 steps a second, one input. `Tuning.kt` holds every feel number, `Galaxy.kt` the galaxies, twists and powers as data, `Tutor.kt` the lessons. |
| `core/.../meta` | What lasts between runs: missions, ranks, tails, the guide's words. `Ledger.kt` is the one place for scores, finishes and unlocks, ready for what may come later. |
| `core/.../gfx` | Camera, matter, shock waves, and the renderer. `Painting.kt` makes the end-of-run picture. |
| `core/.../audio` | One mixer: four music layers, effects in key, and the live ripping sound. |
| `assets/shaders` | All shaders. `lens.frag` marches light around the black hole. |
| `android`, `desktop` | The phone app, and the desktop bench. |
| `tools/make_audio.py` | Makes every sound from scratch. |
| `tools/check_shaders.py` | Finds shader code that measures a pixel after others have left. Desktop cards forgive it, phones show broken lines. |

## Work on it

```
gradle :desktop:run                 # play on a computer, mouse or space bar
gradle :core:test                   # the rules, checked with bots
gradle :android:assembleRelease     # needs the Android SDK
```

`desktop` also has `Balance` (bots play hundreds of runs and print how they went), and `Tour`, `Walk`, `Moments` and `Shots`, which save real frames so the picture can be judged without a phone. `Buttons` presses every button through the real touch input and then throws random fingers at the game. `Cost` measures what a frame costs to draw. `Fair` goes back to just before every hit and tries 32 thumbs to see whether there was a way out. `Career` plays people's first hundred runs and counts how often something good happens. `Practice` times every practice sky. `Contacts` counts every kind of touch and finds silent ones. `Look` takes pictures of what must be understood at a glance. `Soak` plays for hours, with sound, and flies every flight a second time.

## Flight log, for testers only

A test build writes down the last flights on the phone: where each one started, every touch and choice, and a diary with hits, frame rate and heat. The rules use their own sine, power and logarithm (`Exact.kt`), so a flight flown again anywhere ends at the same place to the last bit. Settings, Flight log marks odd moments and hands over one text file, by the player's own tap. Nothing is sent by itself, and the game has no internet permission.

`Tape flights.txt` flies every flight in such a file again, checks it against the marks of the original, and lists what happened. `Tape flights.txt OUT 540 1200 FLIGHT` saves pictures around the marked moments. Use the commit of the build that wrote the file. Players' files never belong in this repository (`flights/` is ignored).

**Before any store release, switch it off:** `flightLog=off` in `gradle.properties`, or `-PflightLog=off`. Such a build records nothing, has no button for it and deletes what a test build left. `StoreCheck` proves that on a computer, and `tools/emulator.sh` on Android 14.

## Smoothness

The frame-rate guard measures real screen time and may lower only the sharpness of the light picture, undoes that when it didn't help, climbs back when the phone has room, and in the end settles for a steady 60. It never drops an effect. Settings has a frame-rate readout. Pause and finished result screens stop drawing altogether.

The font is Unbounded, under the SIL Open Font License (`assets/fonts/OFL.txt`).
