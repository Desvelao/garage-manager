package app.garage_manager.core.share

/** Builds plain text to share or copy. Callers pass labels and values already localised and formatted. */
object ShareText {
    /** A title line followed by "label: value" lines. Blank values are skipped. */
    fun card(title: String, fields: List<Pair<String, String?>>): String =
        buildString {
            append(title.trim())
            for ((label, value) in fields) {
                val v = value?.trim()
                if (!v.isNullOrEmpty()) append('\n').append(label).append(": ").append(v)
            }
        }
}
