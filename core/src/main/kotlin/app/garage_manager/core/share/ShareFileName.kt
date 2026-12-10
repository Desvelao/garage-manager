package app.garage_manager.core.share

/** The name a shared file goes out under: the document's own name, made safe to use as a file name. */
object ShareFileName {
    private const val MAX_LENGTH = 80
    private const val FALLBACK = "document"

    /**
     * "[name].[extension]", or "[name] (2).[extension]" for the second file of a document ([position] is 0-based).
     * Anything but letters, digits, spaces, dots, dashes and underscores becomes an underscore, so the result can never
     * hold a path separator, and a blank name falls back to "document".
     */
    fun of(name: String?, extension: String, position: Int = 0): String {
        val clean = name.orEmpty()
            .map { if (it.isLetterOrDigit() || it in " .-_") it else '_' }
            .joinToString("")
            .trim(' ', '.', '_')
            .take(MAX_LENGTH)
            .trim(' ', '.', '_')
            .ifEmpty { FALLBACK }
        val suffix = if (position > 0) " (${position + 1})" else ""
        return "$clean$suffix.${extension.trimStart('.')}"
    }
}
