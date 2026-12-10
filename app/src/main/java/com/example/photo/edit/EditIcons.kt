package com.example.photo.edit

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** ไอคอนเส้น 24x24 สร้างจาก path เดียวกับในแบบจำลอง */
object EditIcons {
    private fun make(name: String, d: String): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).addPath(
            pathData = PathParser().parsePathString(d).toNodes(),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ).build()

    val Auto = make("auto", "M4 20L15 9M14 4v3M12.5 5.5h3M19 10v3M17.5 11.5h3M7 6v2M6 7h2")
    val Brightness = make("brightness", "M12 8a4 4 0 1 0 0 8 4 4 0 0 0 0-8zM12 2v3M12 19v3M2 12h3M19 12h3M5 5l2 2M17 17l2 2M19 5l-2 2M7 17l-2 2")
    val Contrast = make("contrast", "M12 4a8 8 0 1 0 0 16 8 8 0 0 0 0-16zM12 4v16")
    val Saturation = make("saturation", "M12 3s-6 7-6 11a6 6 0 0 0 12 0c0-4-6-11-6-11z")
    val Warmth = make("warmth", "M10 14V5a2 2 0 0 1 4 0v9a4 4 0 1 1-4 0zM12 9v8")
    val Crop = make("crop", "M6 2v16h16M2 6h16v16")
    val Adjust = make("adjust", "M3 6h9M18 6h3M3 12h3M12 12h9M3 18h11M20 18h1M15 3.5a2.5 2.5 0 1 0 0 5 2.5 2.5 0 0 0 0-5zM9 9.5a2.5 2.5 0 1 0 0 5 2.5 2.5 0 0 0 0-5zM17 15.5a2.5 2.5 0 1 0 0 5 2.5 2.5 0 0 0 0-5z")
    val Filters = make("filters", "M12 3.5a5 5 0 1 0 0 10 5 5 0 0 0 0-10zM8.5 10a5 5 0 1 0 0 10 5 5 0 0 0 0-10zM15.5 10a5 5 0 1 0 0 10 5 5 0 0 0 0-10z")
    val Rotate = make("rotate", "M6 9h9a2 2 0 0 1 2 2v7a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2v-7a2 2 0 0 1 2-2zM9 4h7a4 4 0 0 1 4 4v5M12 1L9 4l3 3")
    val Watermark = make("watermark", "M7 3h10a4 4 0 0 1 4 4v10a4 4 0 0 1-4 4H7a4 4 0 0 1-4-4V7a4 4 0 0 1 4-4zM7 8l2.5 8L12 10l2.5 6L17 8")
    val RotateLeft = make("rotateLeft", "M4 4v6h6M4.5 14a8 8 0 1 0 2-8.5L4 10")
    val RotateRight = make("rotateRight", "M20 4v6h-6M19.5 14a8 8 0 1 1-2-8.5L20 10")
    val FlipH = make("flipH", "M12 3v18M9 7L3 18h6zM15 7l6 11h-6z")
    val FlipV = make("flipV", "M3 12h18M7 9L18 3v6zM7 15l11 6v-6z")
    val Back = make("back", "M15 5l-7 7 7 7")
    val Reset = make("reset", "M4 12a8 8 0 1 0 3-6.2M4 3v4h4")
    val Image = make("image", "M3 5h18v14H3zM3 16l5-5 4 4 3-3 6 6")
    val Close = make("close", "M6 6l12 12M18 6L6 18")
    val Chevron = make("chevron", "M9 5l7 7-7 7")
    val Bookmark = make("bookmark", "M6 3h12v18l-6-4-6 4z")
    val Move = make("move", "M12 3v18M3 12h18M9 6l3-3 3 3M9 18l3 3 3-3M6 9l-3 3 3 3M18 9l3 3-3 3")
    val Calendar = make("calendar", "M4 6h16v14H4zM4 10h16M8 3v4M16 3v4")
    val Clock = make("clock", "M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zM12 7v5l3 2")
    val Pin = make("pin", "M12 21s-6-5.5-6-10a6 6 0 0 1 12 0c0 4.5-6 10-6 10zM12 8.5a2.5 2.5 0 1 0 0 5 2.5 2.5 0 0 0 0-5z")
    val Text = make("text", "M5 6V4h14v2M12 4v16M9 20h6")
    val Trim = make("trim", "M6 3a3 3 0 1 0 0 6 3 3 0 0 0 0-6zM6 15a3 3 0 1 0 0 6 3 3 0 0 0 0-6zM8.1 7.9L20 19M8.1 16.1L20 5")
    val Undo = make("undo", "M9 14L4 9l5-5M4 9h10a6 6 0 0 1 0 12h-3")
    val Redo = make("redo", "M15 14l5-5-5-5M20 9H10a6 6 0 0 0 0 12h3")
    val Play = make("play", "M8 5v14l11-7z")
    val Pause = make("pause", "M8 5v14M16 5v14")
    val Save = make("save", "M5 4h11l3 3v13H5zM8 4v5h7V4M8 20v-6h8v6")
    val Check = make("check", "M5 12l5 5 9-10")
    val Sliders = make("sliders", "M4 7h9M17 7h3M4 17h3M11 17h9M15 4.8a2.2 2.2 0 1 0 0 4.4 2.2 2.2 0 0 0 0-4.4zM9 14.8a2.2 2.2 0 1 0 0 4.4 2.2 2.2 0 0 0 0-4.4z")
    val Info = make("info", "M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zM12 11v5.5M12 7.8v.01")
    val Heart = make("heart", "M12 20s-7-4.4-7-10a4 4 0 0 1 7-2.4A4 4 0 0 1 19 10c0 5.6-7 10-7 10z")
    val Trash = make("trash", "M6 7l1 13h10l1-13M4 7h16M9 7V4h6v3M10 11v6M14 11v6")
    val Share = make("share", "M5 12v8h14v-8M12 15V4M8 8l4-4 4 4")
    val Tag = make("tag", "M3 12V4h8l9 9-8 8zM7.5 7.3v.01")
    /** Solid tag (a hole where the dot is); tinted with the tag colour when a photo has a tag */
    val TagFill: ImageVector = ImageVector.Builder("tagFill", 24.dp, 24.dp, 24f, 24f).addPath(
        pathData = PathParser().parsePathString("M3 12V4h8l9 9-8 8zM8.4 6.2a1.4 1.4 0 1 0 0.01 0z").toNodes(),
        pathFillType = PathFillType.EvenOdd,
        fill = SolidColor(Color.Black),
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 1.9f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    ).build()
    val Search = make("search", "M11 4a7 7 0 1 0 0 14 7 7 0 0 0 0-14zM16.5 16.5L21 21")
    val Grid = make("grid", "M4 4h6.5v6.5H4zM13.5 4H20v6.5h-6.5zM4 13.5h6.5V20H4zM13.5 13.5H20V20h-6.5z")
    val Star = make("star", "M12 3.5l2.6 5.4 5.9.8-4.3 4.1 1 5.9L12 17l-5.2 2.7 1-5.9-4.3-4.1 5.9-.8z")
    val Folder = make("folder", "M3 7a2 2 0 0 1 2-2h4l2 2.5h8a2 2 0 0 1 2 2V18a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z")
    val Plus = make("plus", "M12 5v14M5 12h14")
    val Storage = make("storage", "M4 7c0-1.7 3.6-3 8-3s8 1.3 8 3-3.6 3-8 3-8-1.3-8-3zM4 7v5c0 1.7 3.6 3 8 3s8-1.3 8-3V7M4 12v5c0 1.7 3.6 3 8 3s8-1.3 8-3v-5")
    val Fullscreen = make("fullscreen", "M4 9V4h5M20 9V4h-5M4 15v5h5M20 15v5h-5")
    val Layers = make("layers", "M12 3l9 5-9 5-9-5zM3 12.5l9 5 9-5M3 16.5l9 5 9-5")
    val More = make("more", "M5 12h.01M12 12h.01M19 12h.01")
}
