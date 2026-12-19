package com.mehar.jarvis.vision

import android.view.accessibility.AccessibilityNodeInfo

/**
 * Converts Android AccessibilityNodeInfo trees into [UiNodeSnapshot] structures for
 * [UiGroundingEngine]. Password fields are marked but their text is never copied.
 */
object AccessibilityNodeConverter {

    fun snapshot(
        node: AccessibilityNodeInfo?,
        inheritedPackage: String = "",
        depth: Int = 0
    ): UiNodeSnapshot? {
        if (node == null || depth > UiGroundingEngine.MAX_DEPTH) return null
        val packageName = node.packageName?.toString().orEmpty().ifBlank { inheritedPackage }
        if (node.isPassword) {
            return UiNodeSnapshot(
                packageName = packageName,
                isPassword = true,
                isClickable = node.isClickable,
                isEditable = node.isEditable
            )
        }
        val children = mutableListOf<UiNodeSnapshot>()
        val count = node.childCount.coerceAtMost(UiGroundingEngine.MAX_NODES)
        for (index in 0 until count) {
            val child = runCatching { node.getChild(index) }.getOrNull() ?: continue
            snapshot(child, packageName, depth + 1)?.let(children::add)
            if (children.size >= UiGroundingEngine.MAX_NODES) break
        }
        return UiNodeSnapshot(
            text = node.text?.toString().orEmpty(),
            contentDescription = node.contentDescription?.toString().orEmpty(),
            viewId = node.viewIdResourceName.orEmpty(),
            className = node.className?.toString().orEmpty(),
            packageName = packageName,
            isPassword = false,
            isClickable = node.isClickable,
            isEditable = node.isEditable,
            children = children
        )
    }
}
