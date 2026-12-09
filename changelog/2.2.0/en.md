## Player

- **Automix picks loops by lyrics and voice.** A loop mix is chosen with the lyrics and the vocal mask together, so it no longer cuts a line in half; it is capped at 12 bars with a faster ramp, and plays on past the loop only until a voice comes in. The incoming song is no longer seeked at the end of a loop mix when it is already playing in step.

- **Replay Year ends on the 30th of November.** A year's Replay now counts from December of the year before to the end of November; what you listen to from the 1st of December on goes into next year's Replay.
- **Replay pages, week and month.** The listening stats page is called Replay, offers only the week and the month, and no longer has a Play your Replay button: the story is told once a year, from Home, and these pages keep sharing it as an image. Its two warm glows are now part of the page itself, one at its start and one at its end, the same drawing at either end, and they move with the content instead of vanishing.

## Home

- **Faster, steadier covers for your lists.** The covers of the lists Auden makes are filmed at 720×960 and 30 fps, the page of a list plays that same video, and the picture is carried across the shared transition and faded into it. The cover flies between page and card with a quicker liquid motion and a slight vertical bow, and its colours are read as soon as its pictures are in.
- **The next edition is ready ahead.** The next version of every list and its cover is made while the app is open, and **In a loop** rotates every hour.
- **The Top Picks reshuffle** every time Home loads.
- **Top Picks stay on your phone.** Every song of a Top Pick is kept whole in the song cache, ahead of what else it holds, so they play with no connection.
- **Pull down to refresh with ripples.** Pulling a page down plays ripples in the room it leaves, driven by your finger and running on after you let go; the Library's pull refresh now does something, and letting go short of the limit no longer returns twice.

## Library

- **One list for downloads, device music and cache.** Downloads now holds the downloaded songs, the music in your device's folders and the cached songs as one normal playlist, with the Local music and Cached songs folders gone from the Library and from Recents. It can be pinned, has the playlist's ⋯ menu (less download, delete, duplicate and export), and drops the Songs / Artists / Albums selector and the grid.
- **Sort and filter, in menus of their own.** Sort has its own menu, and Filter has another with a tick for Downloaded, Cached and On this device; Cached starts unticked, and **Clear filters** brings the default back.
- **Show technical data.** A switch at the end of the list's ⋯ menu shows each song's format and bitrate and, at its left, an icon for where it comes from: downloaded, cached or on the device. It is off by default.
- **Keep updated.** An imported playlist has a switch that reads its source each time the app opens and merges what changed.
- **Covers repaired.** The Library's repair also replaces a streamed song's cover when it is a picture file gone from the phone.

- **Library settings.** Under Appearance, a Library page with two switches: **Separate local music folders** brings Local music and Cached songs back as folders of their own, with Downloads holding only what was downloaded, and **Filter local music** brings back the Songs / Artists / Albums selector, the grid and the extra filters on Downloads, Cached songs and Local music.
- **Lighter on the phone.** Keeping the Top Picks' songs in the cache now runs only on Wi-Fi, when the phone is not saving power or warm, one song at a time and without asking again for what is whole; the connection check asks the internet every 20 seconds and only while the app is on screen; the playlists of the Library are no longer rebuilt on every redraw; and the covers are only filmed when the phone has a suitable encoder, is not saving power or warm, and is charging or has most of its battery, and their videos stand still while it is saving power or warm. If the app ever closes while filming a cover, covers are no longer filmed on that phone.
- **Covers with no connection.** When a cover cannot be fetched, the same cover at another size that is already on the phone stands in for it, so the rows, the playlists' mosaics and the Library no longer show grey squares for music that was played before.
- **A note on the merged Downloads.** The first launch after the update shows a short note on why Local music and Cached songs are one list in Downloads, where the artists and albums went, and a button to separate the folders again; it is not shown on a fresh install.
- **A lighter Replay banner.** The two copies of the drops are now one clip made beforehand, so Home decodes one video instead of two and no longer blends a layer over it on every frame; and keeping the Top Picks' songs in the cache now waits for the phone to be charging or nearly full.
- **Copy last crash report.** In Settings › General › Advanced, one tap copies the last uncaught exception and how the app's process last ended (crash, native crash, not responding, killed for memory), with the phone's details, to send to the developer.

## Auden DJ

- **Offline DJ.** With no internet the DJ works from the music on the device, with no request to the internet at all. It speaks with lines downloaded once (Settings › DJ › Offline DJ), none of which names a song, an artist or an album but all of which announce the kind of set that comes: a mood, a decade, a genre, your favourites, an artist, an album or a playlist. It takes no typed requests.
- **Offline mode, the DJ stays.** With offline mode on and a connection, the DJ works as usual but only from your library (never the catalogue, discoveries or charts) and, unless streaming is allowed, only from what is on the device. **Offline DJ only** in the offline settings makes it the offline DJ even with a connection.
- **More kinds of set offline.** Offline, the DJ also builds sets around an artist, a genre, a decade or an album, not just playlists and moods.

## Account

- **No-internet banner.** With no connection for real, a banner in your accent colour says so, and the app is cropped under it with rounded top corners. The offline switch, and every offline setting, is then locked on.
- **Explore leaves the bar offline,** and the DJ button stays, just before the Library.

## Settings

- **Offline mode, a page of its own.** Streaming music (show and play what is not available offline), Search for lyrics (off, lyrics are asked for from the lyrics page), Recommended offline (Top Picks made only with songs available offline) and Offline DJ only.
- **With streaming left off** — the default — offline mode hides the lists and artists with nothing to play on the device, shows only the songs that are there in the ones that have some, and keeps the search history to what can be played. With it on, every list keeps all its songs and plays.

## Look & Glass

- **A liquid navbar drop that follows you.** The drop goes to your finger at once and lifts, is more elastic, and the pill is more solid with a fainter edge; the blur of the liquid glass is lighter (5 dp).
- **Taps get through.** The navbar's tap guard no longer swallows touches in the strip of a bar that is off screen.

## Fixes

- **Offline search** answers from downloads, device music and cached songs, hides searches that cannot be played from the history, and shows the artists of the music on the device with their photos, and its albums, in the Library.
