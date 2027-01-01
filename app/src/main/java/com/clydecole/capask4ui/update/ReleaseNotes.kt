package com.clydecole.capask4ui.update

/**
 * Known `[tag]` prefixes in `changelog`. Unknown tags stay plain text so the JSON author
 * can keep writing free-form notes without breaking the display.
 */
internal enum class ReleaseNoteTag(val key: String) {
    ADD("add"),
    PERF("perf"),
    FIX("fix"),
    REMOVE("remove"),
    REFACTOR("refactor"),
    SEC("sec"),
    DOC("doc"),
    DROP("drop");

    companion object {
        fun fromKey(raw: String): ReleaseNoteTag? {
            val key = raw.trim().lowercase()
            return entries.firstOrNull { it.key == key }
        }
    }
}

internal sealed interface ReleaseNoteItem {
    val text: String

    data class Tagged(val tag: ReleaseNoteTag, override val text: String) : ReleaseNoteItem
    data class Plain(override val text: String) : ReleaseNoteItem
}

/**
 * Parsed `changelog`.
 *
 * Tagged lines are `[tag] text` (case-insensitive tag, exactly one of [ReleaseNoteTag]);
 * unknown or malformed tags remain [ReleaseNoteItem.Plain]. Blank lines are ignored.
 * When [hasTags] is false the UI keeps the original text as one plain paragraph.
 */
internal data class ReleaseNotes(
    val raw: String,
    val items: List<ReleaseNoteItem>,
) {
    val hasTags: Boolean get() = items.any { it is ReleaseNoteItem.Tagged }

    /** Count shown as 「共 N 項改進」 in tagged mode. */
    val itemCount: Int get() = items.size

    companion object {
        private val TAG_LINE = Regex("""^\[([A-Za-z0-9_-]+)]\s*(.*)$""")

        fun parse(text: String): ReleaseNotes {
            val items = text.lineSequence().mapNotNull { line ->
                val trimmed = line.trim()
                if (trimmed.isEmpty()) return@mapNotNull null
                val match = TAG_LINE.matchEntire(trimmed)
                val tag = match?.groupValues?.getOrNull(1)?.let(ReleaseNoteTag::fromKey)
                val body = match?.groupValues?.getOrNull(2)?.trim().orEmpty()
                if (tag != null && body.isNotEmpty()) {
                    ReleaseNoteItem.Tagged(tag, body)
                } else {
                    ReleaseNoteItem.Plain(trimmed)
                }
            }.toList()
            return ReleaseNotes(raw = text.trim(), items = items)
        }
    }
}
