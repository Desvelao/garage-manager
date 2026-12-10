package app.garage_manager.core.share

/** What the app does with content another app shares into it. Pure rules; the Android side only reads the intent. */
object IncomingShareRules {
    enum class Kind { FILES, TEXT, BACKUP }

    const val MAX_FILES = 10
    const val MAX_TEXT = 2000
    const val MAX_TITLE = 120

    const val ACTION_SEND = "android.intent.action.SEND"
    const val ACTION_SEND_MULTIPLE = "android.intent.action.SEND_MULTIPLE"
    const val ACTION_VIEW = "android.intent.action.VIEW"

    /** The kind of content an intent carries, or null when the app does not take it. Parameters in the type are ignored. */
    fun classify(action: String?, mimeType: String?): Kind? {
        val type = mimeType?.substringBefore(';')?.trim()?.lowercase() ?: return null
        val isFile = type == "application/pdf" || type.startsWith("image/")
        val isZip = type == "application/zip" || type == "application/x-zip-compressed"
        return when (action) {
            ACTION_SEND -> when {
                isZip -> Kind.BACKUP
                isFile -> Kind.FILES
                type == "text/plain" -> Kind.TEXT
                else -> null
            }
            ACTION_SEND_MULTIPLE -> if (isFile) Kind.FILES else null
            ACTION_VIEW -> if (isZip) Kind.BACKUP else null
            else -> null
        }
    }

    /** Only content:// URIs are read: a file:// URI would let another app point us at our own private files. */
    fun isAcceptedUriScheme(scheme: String?): Boolean = scheme.equals("content", ignoreCase = true)

    /** A title (first non-blank line, cut at [MAX_TITLE]) and the rest as notes; null for blank text. */
    data class TextParts(val title: String, val notes: String)

    fun splitText(text: String?): TextParts? {
        val clean = text?.trim()?.take(MAX_TEXT) ?: return null
        if (clean.isEmpty()) return null
        val lines = clean.lines()
        val first = lines.first { it.isNotBlank() }.trim()
        val title = first.take(MAX_TITLE).trim()
        val rest = buildString {
            if (first.length > MAX_TITLE) append(first.drop(MAX_TITLE).trim()).append('\n')
            append(lines.dropWhile { it.isBlank() }.drop(1).joinToString("\n"))
        }.trim()
        return TextParts(title, rest)
    }
}
