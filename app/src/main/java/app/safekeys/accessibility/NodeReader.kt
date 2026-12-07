package app.safekeys.accessibility

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Flattens the accessibility tree of the open window into [ScreenNode]s.
 * Password fields are marked and their text is never copied.
 */
object NodeReader {

    private const val MAX_NODES = 1_500
    private const val WA_MESSAGE = ":id/message_text"
    private const val WA_STATUS = ":id/status"

    fun read(root: AccessibilityNodeInfo, packageName: String, rtl: Boolean): ScreenSnapshot? {
        val window = Rect()
        root.getBoundsInScreen(window)
        if (window.width() <= 0 || window.height() <= 0) return null

        val nodes = ArrayList<ScreenNode>()
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.addLast(root)
        var visited = 0
        val r = Rect()

        while (stack.isNotEmpty() && visited < MAX_NODES) {
            val node = stack.removeLast()
            visited++
            if (!node.isVisibleToUser) continue

            for (i in node.childCount - 1 downTo 0) {
                node.getChild(i)?.let { stack.addLast(it) }
            }

            val password = node.isPassword
            val editable = node.isEditable
            val text = when {
                password -> ""
                node.text != null -> node.text.toString()
                node.childCount == 0 && node.contentDescription != null -> node.contentDescription.toString()
                else -> null
            }
            if (text == null && !editable) continue

            node.getBoundsInScreen(r)
            val viewId = node.viewIdResourceName
            nodes.add(
                ScreenNode(
                    // The message being typed is never read here (the keyboard handles outgoing text).
                    text = if (editable) "" else text.orEmpty(),
                    left = r.left - window.left,
                    top = r.top - window.top,
                    right = r.right - window.left,
                    bottom = r.bottom - window.top,
                    viewId = viewId,
                    editable = editable,
                    password = password,
                    outgoingMarker = viewId?.endsWith(WA_MESSAGE) == true && bubbleHasStatusTick(node),
                ),
            )
        }
        return ScreenSnapshot(packageName, window.width(), window.height(), rtl, nodes)
    }

    /** WhatsApp shows a sent/read tick (view id ":id/status") only on the user's own bubbles. */
    private fun bubbleHasStatusTick(messageNode: AccessibilityNodeInfo): Boolean {
        var bubble: AccessibilityNodeInfo? = messageNode.parent
        repeat(2) {
            val b = bubble ?: return false
            if (hasDescendantWithIdSuffix(b, WA_STATUS, depth = 3)) return true
            bubble = b.parent
        }
        return false
    }

    private fun hasDescendantWithIdSuffix(node: AccessibilityNodeInfo, suffix: String, depth: Int): Boolean {
        if (node.viewIdResourceName?.endsWith(suffix) == true) return true
        if (depth == 0) return false
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            if (hasDescendantWithIdSuffix(child, suffix, depth - 1)) return true
        }
        return false
    }
}
