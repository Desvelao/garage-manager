package app.garage_manager.core.common

/** The trimmed text, or null when nothing is left: optional text fields are stored as null, never as "". */
fun String.trimToNull(): String? = trim().ifEmpty { null }
