## Player

- **Premium quality no longer holds up a track.** A song starts at once on the ordinary stream, and YouTube Premium's higher quality is swapped in under the music when it arrives, instead of the track waiting for it.
- **Chromecast volume.** While you cast, the volume buttons of the phone now move the Chromecast's volume.
- **Videos become tracks.** *Replace videos with tracks* (before, *Prefer music-only version*) also looks for the audio of a music video in your installed addons and plays the fastest result; if nothing is found, the video keeps its picture.
- **Dolby.** AC-4 plays with Android's own Dolby decoder and is tagged Dolby Atmos like E-AC-3.
- **LDAC suggestion.** If your headphones offer a lossless Bluetooth codec but the phone chose AAC, Auden says so. It never changes the codec by itself.
- **Reconnect and resume.** A new switch resumes the music when a Bluetooth audio device connects, next to spatial audio.
- **Now Playing options.** *Keep screen on* while the player is open, and *Hide the handle* at the top of the player.
- **Haptics.** One switch under Settings > Advanced > Miscellaneous turns on or off the buzz of the controls, of pause and resume, and of the watch.
- **Lyrics.** Duet tags (v1:/v2:) no longer show as lyrics, escaped punctuation reads right, and a lyric line from the previous song no longer lingers while the next song's lyrics load. The lyrics share card handles right-to-left and Indic scripts and keeps its clip to the song.
- **Android Auto.** Four tabs in the car, with sharp covers, search that also finds your downloaded and local music offline, and a Shuffle tile on any list.
- **Resumes where you were**, with lists kept apart per account and per profile.
- **A steady queue.** It no longer jumps to the top while a song plays, and the progress follows seeks and Repeat One.
- **Listen Together from the car:** start a party with its QR, and leave with two taps. A locked guest is told why a control is refused.

## Home

- **Animate cover.** The menu (three dots) of the lists made for you has a new row: **Animate cover** makes the cover's animation, **Animating cover** shows its progress while it is made, and **Regenerate cover** makes it again and replaces the current one when it is done.

## Library

- **Choose what the grid shows.** When you edit the Library's sections, the title of the grid under them becomes a choice: what was added lately, what was played, or every playlist.
- **Download any list.** Lists in your Library now have a Download button in the place of "Add". It shows a progress ring while it downloads, stops where it is if you press it, and asks before deleting when the list is already downloaded. Downloading a list also adds it to your Library.
- **Albums keep their whole track list.** A downloaded album remembers every official track and their order; offline, the ones you have not downloaded stand locked. An album in your Library has the same page as one opened from outside.
- **Date added.** Sorting a playlist by "Date added" now uses the day each song went into it, not the date of its file.
- **Offline detection.** Lists find the songs you already have downloaded or in your local music more reliably, so an album is no longer shown as blocked offline when its songs are on your phone.
- **One song, many releases.** If you have downloaded a song, its other releases (the single and the album track, for example) show as available offline with that file, play it with the cover and details of the release you opened, and are not downloaded again when you download the album.
- **Covers stay on your phone.** The covers of your playlists, albums, followed artists and Recents are kept in the app's own storage and removed only when nothing in the Library uses them, so they show with no connection at any time.
- **Smoother Library.** Entering the Library opens only the rows you can see, with no waiting and no placeholders.

## Account

- **Resonance.** A new scrobbler under *Account and scrobbling*: server, user and API key (hidden), and a threshold. A play counts once, after 45% of it was really listened, queued durably if the server is down. A server over plain http:// is only accepted on your local network.

## Settings

- **Proxy for addons.** Under *Sources*, a global proxy and one per source. If the proxy fails, the request fails: it never goes out directly. Plain http:// addons are allowed on the local network only.
- **Svenska and فارسی** join the languages.

## Fixes

- **Open artist and open album offline.** With no connection, these buttons open the page you have on your phone instead of showing an error.
- **Artist pages offline.** With offline mode on, an artist of your music has the same page as one from the internet: downloaded songs, albums, singles and EPs, the artist's description and their signature, which are kept for each artist once you have seen them with a connection.
- **Jam.** Removing or reordering a song queued twice acts on the upcoming copy, leaving a party ends that device's control, and a locked guest's AutoPlay toggle is refused.
- **Spotify import.** A batch that fails is retried and reported; the count shows the songs really added. The in-app sign-in gets past Spotify's email step again.
- **Smaller fixes.** *Download all* on a playlist gets the whole playlist, *Remove from history* finds its token, a Discord button with {song_name} no longer takes the card down, the update download resumes with a progress ring, and addon links shared as base64 are accepted.
