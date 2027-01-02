package com.clydecole.capask4ui.update

/**
 * `changelog` 中已知的 `[tag]` 前綴。未知的標籤會保留為純文字，讓 JSON 作者
 * 可以繼續寫自由格式的說明而不會破壞顯示。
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
 * 解析後的 `changelog`。
 *
 * 帶標籤的行是 `[tag] text`（標籤不分大小寫，且必須是 [ReleaseNoteTag] 之一）；
 * 未知或格式錯誤的標籤會保留為 [ReleaseNoteItem.Plain]。空行會被忽略。
 * 當 [hasTags] 為 false 時，UI 會把原始文字保留成一段純文字。
 */
internal data class ReleaseNotes(
    val raw: String,
    val items: List<ReleaseNoteItem>,
) {
    val hasTags: Boolean get() = items.any { it is ReleaseNoteItem.Tagged }

    /** 帶標籤模式下顯示為「共 N 項改進」的數量。 */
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
