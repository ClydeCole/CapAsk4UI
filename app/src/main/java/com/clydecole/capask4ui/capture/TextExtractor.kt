package com.clydecole.capask4ui.capture

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo

object TextExtractor {
    private const val MAX_CHARS = 20_000

    fun extract(service: AccessibilityService): String {
        val root = service.rootInActiveWindow
            ?: service.windows.firstOrNull { it.isActive }?.root
            ?: service.windows.firstOrNull()?.root
            ?: return ""

        val items = LinkedHashMap<String, Rect>()
        walk(root, items)

        val joined = items.entries
            .sortedWith(compareBy({ it.value.top }, { it.value.left }))
            .joinToString(", ") { "(${it.key})" }

        return if (joined.length > MAX_CHARS) joined.substring(0, MAX_CHARS) else joined
    }

    private fun walk(node: AccessibilityNodeInfo?, out: MutableMap<String, Rect>) {
        if (node == null) return

        val label = sequenceOf(node.text, node.contentDescription, node.hintText)
            .mapNotNull { it?.toString()?.trim() }
            .firstOrNull { it.isNotEmpty() }

        if (label != null && label !in out) {
            val bounds = Rect()
            node.getBoundsInScreen(bounds)
            out[label] = bounds
        }

        for (index in 0 until node.childCount) {
            walk(node.getChild(index), out)
        }
    }
}
