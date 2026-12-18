## Look & Glass

- **The launch animation plays smoothly again.** While the app was built under the logo's animation, the animation stuttered. It now plays on its own surface that the app's start-up cannot hold up, and the app is built in steps so it is ready when the animation ends.

## Fixes

- **A lighter start-up.** The genres of your listening record and the YouTube token check no longer hold the screen while the app opens.
- **Searching and loading no longer stop working until you restart the app.** Closing the Discord connection (when presence stops or an account is looked up) shut down the network threads the whole app shares, and every request after it failed with "executor rejected". They now stay alive for as long as the app does.
- **The screen always matches the tab bar's selector.** A touch that moved the selector but ended without opening its tab (a hold that slid off the tab, a press the system cancelled) left the selector on one tab and the screen on another. Once the selector rests, the screen is now its tab.
- **Playlists kept on your device can be reordered again.** After moving a song, Save stayed greyed out because those playlists were compared as if nothing had changed.
