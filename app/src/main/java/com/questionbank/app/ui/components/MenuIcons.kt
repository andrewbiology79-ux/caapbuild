package com.questionbank.app.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Outline icons of the two three-dot menus, on a 24 x 24 grid with one stroke width. No new library; `Icon` tints them. */
object MenuIcons {
    val JsonAdd: ImageVector by lazy {
        outline(
            "JsonAdd",
            "M8 4H7a2 2 0 0 0-2 2v4a2 2 0 0 1-2 2a2 2 0 0 1 2 2v4a2 2 0 0 0 2 2h1",
            "M16 4h1a2 2 0 0 1 2 2v4a2 2 0 0 0 2 2a2 2 0 0 0-2 2v4a2 2 0 0 1-2 2h-1",
            "M12 9v6",
            "M9 12h6",
        )
    }
    val SelectAll: ImageVector by lazy {
        outline(
            "SelectAll",
            "M5 3h14a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2z",
            "M7.5 12l3 3l6-6",
        )
    }
    val Deselect: ImageVector by lazy {
        outline(
            "Deselect",
            "M5 3h14a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2z",
            "M8 12h8",
        )
    }
    val Copy: ImageVector by lazy {
        outline(
            "Copy",
            "M10 8h9a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2h-9a2 2 0 0 1-2-2v-9a2 2 0 0 1 2-2z",
            "M16 4a2 2 0 0 0-2-1H5a2 2 0 0 0-2 2v9a2 2 0 0 0 1 2",
        )
    }
    val Cut: ImageVector by lazy {
        outline(
            "Cut",
            "M3 6a3 3 0 1 0 6 0a3 3 0 1 0-6 0",
            "M3 18a3 3 0 1 0 6 0a3 3 0 1 0-6 0",
            "M8.12 8.12L12 12",
            "M20 4L8.12 15.88",
            "M14.8 14.8L20 20",
        )
    }
    val Paste: ImageVector by lazy {
        outline(
            "Paste",
            "M9 2h6a1 1 0 0 1 1 1v2a1 1 0 0 1-1 1H9a1 1 0 0 1-1-1V3a1 1 0 0 1 1-1z",
            "M16 4h2a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2h2",
            "M9 12h6",
            "M9 16h6",
        )
    }
    val PasteAfter: ImageVector by lazy {
        outline(
            "PasteAfter",
            "M5 3h14a2 2 0 0 1 2 2v3a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2z",
            "M12 13v8",
            "M8 17l4 4l4-4",
        )
    }
    val PasteBefore: ImageVector by lazy {
        outline(
            "PasteBefore",
            "M5 14h14a2 2 0 0 1 2 2v3a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-3a2 2 0 0 1 2-2z",
            "M12 11V3",
            "M8 7l4-4l4 4",
        )
    }
    val Delete: ImageVector by lazy {
        outline(
            "Delete",
            "M3 6h18",
            "M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6",
            "M8 6V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2",
            "M10 11v6",
            "M14 11v6",
        )
    }
    val FolderAdd: ImageVector by lazy {
        outline(
            "FolderAdd",
            "M4 20a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4l2 3h10a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2z",
            "M12 10v6",
            "M9 13h6",
        )
    }
    val FolderSync: ImageVector by lazy {
        outline(
            "FolderSync",
            "M4 20a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4l2 3h10a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2z",
            "M8 13h8",
            "M13 10l3 3l-3 3",
        )
    }
    val Concept: ImageVector by lazy {
        outline(
            "Concept",
            "M9 18h6",
            "M10 22h4",
            "M15 14c.2-1 .7-1.7 1.5-2.5c1-.9 1.5-2.2 1.5-3.5a6 6 0 0 0-12 0c0 1 .2 2.2 1.5 3.5c.7.7 1.3 1.5 1.5 2.5",
        )
    }
    val Zip: ImageVector by lazy {
        outline(
            "Zip",
            "M3 3h18a1 1 0 0 1 1 1v3a1 1 0 0 1-1 1H3a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1z",
            "M4 8v11a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8",
            "M10 12h4",
        )
    }
    val Open: ImageVector by lazy {
        outline(
            "Open",
            "M15 3h6v6",
            "M10 14L21 3",
            "M18 13v6a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h6",
        )
    }
    val Edit: ImageVector by lazy {
        outline(
            "Edit",
            "M17 3a2.85 2.85 0 0 1 4 4L7.5 20.5L2 22l1.5-5.5z",
            "M15 5l4 4",
        )
    }
    val Reference: ImageVector by lazy {
        outline(
            "Reference",
            "M2 3h6a4 4 0 0 1 4 4v14a3 3 0 0 0-3-3H2z",
            "M22 3h-6a4 4 0 0 0-4 4v14a3 3 0 0 1 3-3h7z",
        )
    }
    val Search: ImageVector by lazy {
        outline(
            "Search",
            "M3 11a8 8 0 1 0 16 0a8 8 0 1 0-16 0",
            "M21 21l-4.3-4.3",
        )
    }
    val Invert: ImageVector by lazy {
        outline(
            "Invert",
            "M8 3L4 7l4 4",
            "M4 7h16",
            "M16 21l4-4l-4-4",
            "M20 17H4",
        )
    }
    val Star: ImageVector by lazy {
        outline(
            "Star",
            "M12 2l3.09 6.26L22 9.27l-5 4.87l1.18 6.88L12 17.77l-6.18 3.25L7 14.14L2 9.27l6.91-1.01z",
        )
    }
    val Duplicate: ImageVector by lazy {
        outline(
            "Duplicate",
            "M10 8h9a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2h-9a2 2 0 0 1-2-2v-9a2 2 0 0 1 2-2z",
            "M16 4a2 2 0 0 0-2-1H5a2 2 0 0 0-2 2v9a2 2 0 0 0 1 2",
            "M14.5 11.5v6",
            "M11.5 14.5h6",
        )
    }
    val CancelCut: ImageVector by lazy {
        outline(
            "CancelCut",
            "M3 7v6h6",
            "M21 17a9 9 0 0 0-15-6.7L3 13",
        )
    }
    val Lock: ImageVector by lazy {
        outline(
            "Lock",
            "M5 11h14a2 2 0 0 1 2 2v7a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-7a2 2 0 0 1 2-2z",
            "M7 11V7a5 5 0 0 1 10 0v4",
        )
    }

    private fun outline(name: String, vararg paths: String): ImageVector {
        val builder = ImageVector.Builder(name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        paths.forEach {
            builder.addPath(
                pathData = addPathNodes(it),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
        return builder.build()
    }
}
