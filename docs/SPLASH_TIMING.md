# Splash timing

The launch splash plays `res/raw/splash_{light,dark}_fast.mp4` (580 ms, 60 fps), baked by `tools/splash/bake_splash.py`
out of the original `splash_{light,dark}.mp4` (kept in the repo). The bake redistributes time non-linearly:

| Output time | What happens | Source time |
|---|---|---|
| 0–120 ms | the glass sphere appears and grows | 0.12–0.25 s |
| 120–250 ms | the sphere becomes the rectangular icon | 0.25–0.36 s |
| 250–480 ms | the chromatic reflections run over the glass icon (about 3.2× the original speed) and the logo forms | 0.36–1.10 s |
| 480–580 ms | the glass and its reflections vanish; the video ends on the clean logo | 1.10–1.26 s |

Speeds are blended over a 70 ms window so they change gradually.

`LaunchSplash` does the rest at run time, once the app under it is ready (it waits at most 3 s, holding the logo):

1. the logo goes on shrinking from where the video leaves it (which is still shrinking, at about -1.1 of its size a second) down to 59% of that in 160 ms, speeding up without a pause: the curve starts at the video's own speed. It fades and blurs (0 to 6 dp) as it goes;
2. at the same time the app comes up to it from further in: opacity 0 to 1 (the page it stands on clears), scale 108% to 100% and blur 8 dp to 0, over 270 ms, decelerating.

The splash's picture of the logo is a copy of the video's surface taken as the video ends and swapped in while the logo is already moving, at the same pixels and scale, so the swap is not seen. Total target: 850–950 ms with the app ready.

On a first launch it hands the logo over instead (`LogoLanding`). The video plays to its end; the logo, as a cut-out
(`drawable-nodpi/splash_logo*.webp`), goes on the app's spring, on a surface and a thread of its own (`LogoFlight`) since the app is starting meanwhile, to where the setup's intro has the same drawing, at 0.5901 of the
size; the intro is held under it at 1.84 s, inside the stretch where its logo stands still (1.40 to 1.93 s), and plays on from there.
Each theme's ink and page turn from one video's to the other's on the way. With "Reduce animation" on, the usual way out.
