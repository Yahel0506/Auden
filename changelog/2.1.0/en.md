## Player

- **Replay Year.** Your year in music as animated stories you can share, opened from Home.
- **Replay Year, full screen.** The year is told by scrolling down, card by card, with one bar in your accent colour for how far along you are and an arrow inviting the next swipe once a card has played; nothing moves on by itself. Behind it, liquid chrome in each card's own colours, taken from its cover or picture, sways gently and flows into the next card's shape as you go. All of it is filmed by the app once and then only played.
- **Replay Year banner.** From the first to the thirty-first of December, Home opens on a banner of the logo's drops, in the dark whatever the theme, with the year in large type and REPLAY over it; it replaces the small REPLAY button beside the name.
- **Lyrics from YouTube Music.** Timed lyrics come from YouTube Music, synced lyrics are preferred over plain ones, a CJK title's romanization is matched, and the sweep holds steady through pause and resume.
- **Musixmatch and PaxSenix are gone.** Both lyrics sources are removed after a legal notice.
- **Outside controls act like the app's.** Next, Previous and seeking from the notification, a headset or Android Auto behave like the in-app buttons, including while casting and with shuffle on, and the app's own shuffle is what outside controls see. Next no longer likes the song, and starting a new list in Android Auto no longer crashes or resumes at the wrong song.
- **No lost or repeated songs.** A crossfade hands over without losing a song, repeat-all no longer crossfades a song into itself, and the sleep timer pauses whatever is playing — phone, Cast or watch.
- **Covers that stay put.** The player's cover no longer flickers or drops to a low-resolution copy between songs, and local tracks and opened files show their own cover.
- **Lists play as shown.** A playlist or album sorted by you plays in the order you see.
- **AC-4 audio** plays through FFmpeg.
- **Steadier USB DACs.** The playback position no longer drifts after an underrun or at the end of a track, short USB packets no longer cut the output, and the DAC's volume is remembered per device.
- **Honest audio.** 16-bit sources stay bit-exact on 16-bit outputs, the limiter catches crossfade and echo peaks, Bluetooth with a lossy codec is never called lossless, and the pipeline reports only what was measured. LDAC, LHDC, aptX Lossless and Samsung UHQ keep the addons that need lossless output working.
- **Cross-device playback is far lighter.** Connect now sends a state only when something really changes and the server drops repeats, so a room costs a fraction of the requests it did.

- **Covers for the lists Auden makes.** Every list made for you — In a loop, New for you, Likes mix, Because you like, Genre mix, Deep cuts — has its own Liquid Glass cover, and so do the Replay lists, which take their banner. Each is filmed once as a short video when its list is made and played as such, so Home no longer draws them live, and they keep moving while you scroll.
- **A cover's own colours.** A list's page is tinted, and its cover dissolves into the page, from the list's own cover rather than from an album inside it.
- **In a loop changes with every start,** and so does the order of the Top Picks.
- **Genre mix** comes back: the genre lookup no longer fails on phones set to Spanish (US), and the artists' photos on its cover are no longer tiny.

## Library

- **A library of your own.** Whatever you save — from YouTube Music, Spotify, a link or a file — is stored in Auden as its own album, playlist or artist, with no mark of where it came from. Every imported list keeps an "Update from source" in its menu.
- **Save anything without an account.** Artists, albums, playlists and songs can all be saved to the Library without signing in to anything.
- **Albums stay albums.** Importing an album from another service no longer saves it as a playlist.
- **Recents includes what you saved.** It now covers what you saved recently, not only what you played.
- **Newest first, as a list or a grid.** Every section of the Library lists its items from newest to oldest, with a switch at the top right between a list (the default) and a grid.
- **Unlink a wrong match.** A local song that was matched to the wrong streaming version can be unlinked from its menu, with Undo, and the automatic matching won't link that pair again.
- **Find a playlist** when adding a song, and local albums can be sorted by track number.
- **Tap the active tab** to scroll to the top.
- **Downloads survive.** Queued downloads continue after the app is closed or killed, start over cleanly instead of appending to a broken file, say so when storage is full, and no longer notify twice.

## Import & Transfer

- **Services live in Transfer.** YouTube Music and Spotify are only places to bring music from. The old Spotify Library screen is gone, and the YouTube Music account picker lives only in the transfer from YouTube Music.

## Account

- **Just your card.** The account sheet shows your Auden account and no longer lets you choose between YouTube Music accounts.
- **Offline mode.** When there is no connection, or the internet can't be reached, the app switches by itself to what is on your device — no waiting for data that will never arrive, and nothing that needs the internet, like the DJ or YouTube Music search. A switch in the account sheet turns it on by hand even when you are connected.

## Settings

- **YouTube Premium audio** moves to the Audio quality settings, with its own account choice.
- **Safer updates.** A downloaded update is checked against its published SHA-256 and size before it installs.
- **Private by default.** Credentials of parties, addons and testers are stored encrypted and kept out of backups, Copy Log hides signed links and tokens, and the anonymous app-open count is off.
- **Tighter security.** Modules can't reach your home network or run injected code, addons and redirects don't receive credentials meant for another server, your WebDAV password only goes to your WebDAV server, rejoining a Listen Together party needs your own membership token, and only trusted apps can control playback.
- **Scrobbles aren't lost.** Last.fm and ListenBrainz scrobbles made offline are queued and sent later.
