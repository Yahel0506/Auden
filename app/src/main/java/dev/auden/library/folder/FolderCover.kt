package dev.auden.library.folder

import dev.auden.library.io.PlaylistMatcher.Companion.normalize

/** Which of the pictures beside a folder's songs is their cover. */
internal object FolderCover {
    private val IMAGES = setOf("jpg", "jpeg", "png", "webp")

    /** Names other players and rippers give it, most usual first. */
    private val NAMES = listOf("cover", "folder", "front", "portada", "albumart", "caratula", "album", "artwork")

    /** The rest of a booklet, however its name begins. */
    private val NOT_THE_FRONT = setOf("back", "inside", "inlay", "booklet", "disc", "cd", "trasera", "contraportada")

    fun isImage(name: String): Boolean = name.substringAfterLast('.', "").lowercase() in IMAGES && !name.startsWith(".")

    /**
     * The cover among [images]: one named as covers are, else one named as the folder or its one album, else the only
     * picture there. Those last two are only for a folder that is an album ([albums], the names its songs give): in one with
     * music of all kinds, a loose picture is nobody's cover.
     */
    fun pick(images: List<String>, folder: String, albums: () -> Set<String>): String? {
        val fronts = images.filter { name -> words(name).none { it in NOT_THE_FRONT } }
        NAMES.forEach { wanted ->
            // Windows leaves a small copy beside the large one.
            fronts.filter { key(it).startsWith(wanted) }.minWithOrNull(compareBy({ "small" in key(it) }, { it.length }))?.let { return it }
        }
        if (fronts.isEmpty()) return null
        val named = albums()
        if (named.size > 1) return null
        val titles = (named + folder).map(::normalizeAll).filter { it.isNotEmpty() }
        return fronts.firstOrNull { stem(it) in titles } ?: fronts.singleOrNull()
    }

    private fun stem(name: String) = normalizeAll(name.substringBeforeLast('.'))
    private fun key(name: String) = stem(name).replace(" ", "")
    private fun words(name: String) = stem(name).split(' ')

    /** [normalize] without losing what is in brackets, as a file may be named with nothing else. */
    private fun normalizeAll(text: String) = normalize(text.replace(Regex("""[()\[\]]"""), " "))
}
