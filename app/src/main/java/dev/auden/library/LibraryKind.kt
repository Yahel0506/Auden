package dev.auden.library

/**
 * What a list is in Auden's library — a playlist or an album — whatever service it was brought from. The library
 * is Auden's own: the source id is kept only as a hidden hint (to refresh from, to avoid copying twice), and this
 * is the one place that reads a kind off it, when a list is first saved and when old rows are migrated (the SQL of
 * `AudenDb.MIGRATION_9_10` says the same thing; a test keeps the two together).
 */
object LibraryKind {
    const val PLAYLIST = "PLAYLIST"
    const val ALBUM = "ALBUM"

    /** Source ids of albums that [PlaylistOrigin] has no service for. */
    const val DEEZER_ALBUM = "deezer:album:"

    fun of(sourceId: String?): String {
        val source = sourceId?.trim().orEmpty()
        if (source.startsWith(DEEZER_ALBUM)) return ALBUM
        return if (PlaylistOrigin.of(source)?.kind == OriginKind.ALBUM) ALBUM else PLAYLIST
    }

    fun isAlbum(kind: String?) = kind == ALBUM
}
