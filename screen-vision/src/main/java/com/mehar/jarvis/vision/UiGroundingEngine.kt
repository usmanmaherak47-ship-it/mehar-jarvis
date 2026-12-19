package com.mehar.jarvis.vision

import com.mehar.jarvis.automation.SensitivePackageGuard

data class UiNodeSnapshot(
    val text: String = "",
    val contentDescription: String = "",
    val viewId: String = "",
    val className: String = "",
    val packageName: String = "",
    val isPassword: Boolean = false,
    val isClickable: Boolean = false,
    val isEditable: Boolean = false,
    val children: List<UiNodeSnapshot> = emptyList()
)

data class GroundedNode(
    val label: String,
    val viewId: String,
    val className: String,
    val packageName: String,
    val clickable: Boolean,
    val editable: Boolean,
    val path: String
)

/**
 * Pure, screen-reader-style grounding over a snapshot tree. It never captures pixels,
 * never reads password fields or their subtrees, skips sensitive packages, and redacts
 * OTP/credential-like labels before exposing them to the agent engine.
 */
object UiGroundingEngine {

    const val MAX_NODES = 200
    const val MAX_DEPTH = 25
    const val MAX_LABEL_CHARS = 500

    private val SENSITIVE_LABEL_REGEX = Regex(
        "(?i)\\b(otp|one[- ]time|verification code|passcode|cvv|pin|password)\\b"
    )
    private val WHITESPACE = Regex("\\s+")

    fun collectNodes(
        root: UiNodeSnapshot,
        packageName: String = root.packageName,
        extraBlockedPackages: Set<String> = emptySet()
    ): List<GroundedNode> {
        val effectiveRootPackage = packageName.ifBlank { root.packageName }
        if (SensitivePackageGuard.isSensitivePackage(effectiveRootPackage, extraBlockedPackages)) {
            return emptyList()
        }
        val out = mutableListOf<GroundedNode>()
        traverse(root, effectiveRootPackage, 0, "0", extraBlockedPackages, out)
        return out
    }

    fun findMatches(nodes: List<GroundedNode>, query: String): List<GroundedNode> {
        val clean = query.trim()
        if (clean.isEmpty()) return emptyList()
        return nodes.filter { node ->
            node.label.contains(clean, ignoreCase = true) ||
                node.viewId.contains(clean, ignoreCase = true)
        }
    }

    fun sanitizeLabel(raw: String): String {
        val clean = raw.replace(WHITESPACE, " ").trim()
        if (clean.isEmpty()) return ""
        if (SENSITIVE_LABEL_REGEX.containsMatchIn(clean)) return "[REDACTED]"
        return clean.take(MAX_LABEL_CHARS)
    }

    private fun traverse(
        node: UiNodeSnapshot,
        inheritedPackage: String,
        depth: Int,
        path: String,
        extraBlockedPackages: Set<String>,
        out: MutableList<GroundedNode>
    ) {
        if (out.size >= MAX_NODES || depth > MAX_DEPTH) return
        // Never read text/children beneath a password field.
        if (node.isPassword) return

        val effectivePackage = node.packageName.ifBlank { inheritedPackage }
        if (SensitivePackageGuard.isSensitivePackage(effectivePackage, extraBlockedPackages)) return

        val label = sanitizeLabel(node.contentDescription.ifBlank { node.text })
        if (label.isNotEmpty()) {
            out.add(
                GroundedNode(
                    label = label,
                    viewId = node.viewId,
                    className = node.className,
                    packageName = effectivePackage,
                    clickable = node.isClickable,
                    editable = node.isEditable,
                    path = path
                )
            )
            if (out.size >= MAX_NODES) return
        }
        node.children.forEachIndexed { index, child ->
            traverse(child, effectivePackage, depth + 1, "$path.$index", extraBlockedPackages, out)
            if (out.size >= MAX_NODES) return
        }
    }
}
