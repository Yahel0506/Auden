# The library is Auden's own (Room v10)

- **Entities.** A list saved from any source is a `playlist` row of Auden's own with a stored `kind` (`PLAYLIST` / `ALBUM`,
  `dev.auden.library.LibraryKind`). The source id (`sourceId`, `playlist_origin`, `followed_artist.originService/originId`) is
  only a hidden hint for "Update from its source" and for not copying twice. No section draws a Spotify / YouTube Music mark.
- **Migration 9 -> 10** (`AudenDb.MIGRATION_9_10`, hand-written, never downgraded): adds `playlist.kind` and converts what is
  already saved. Album = a Spotify/Apple/Tidal/Deezer album id, a YouTube Music `MPREb…` / `OLAK5uy…` id (with or without `VL`),
  or — for lists saved with no source (old pasted YouTube Music album links) — two or more songs that all name one album that
  is the list's own title. Tests: `AudenDbMigrationTest`, `LibraryKindTest`.
- **Following needs no account.** `FollowedArtists.follow/unfollow` write the library table; the artist page's star follows in
  Auden whether or not anyone is signed in (a YouTube Music channel subscription is kept in step when one is on offer).
- **Order.** `LibraryOrder` (pure): every section is newest first by `ShelfItem.addedAt` (a playlist's `updatedAt`, an artist's
  `addedAt`; downloads have no date and follow). "Mis favoritas"/Liked Music stay on top; pinned lists stay before the rest.
  **Recents** = played (`RecentSource.at`, dated since this version) + saved (playlist `addedAt`, artist `addedAt`), merged by the
  later date, deduplicated, capped at 12; entries remembered before dates existed follow the dated ones in their old order.
- **View.** One global preference (`AppSettings.librarySectionViewType`, list by default) for every section page, chosen
  with the list | grid switch at the top right.
- **Update from its source** is in the menu of every list that has a source; when it cannot be read (Spotify album, Apple Music /
  Tidal without a session) the dialog says why.

## YouTube Music's library in this one (2.5.1)

Off as it comes. With "Show its library" on (Account & integrations › YouTube Music), the account's playlists, albums, artists
and podcasts are listed live in the same sections, after what is Auden's own and with nothing of them copied; a list already
copied or downloaded is not repeated, and offline they are not there. "Sync what you listen to" tells the account what
`ListeningRecorder` counts. Both live in `dev/auden/ytmusic` and `ui/screens/YtMusicOptions.kt`, for 3.0.0 to lift them out
into an addon.
