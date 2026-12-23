package io.github.hankhali.mytv.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** mytv's own line icons (24×24). Tinted by whatever draws them. */
object AppIcons {
    val LiveTv = lineIcon(
        "LiveTv",
        "M5,7.5 H19 A2,2 0 0 1 21,9.5 V18 A2,2 0 0 1 19,20 H5 A2,2 0 0 1 3,18 V9.5 A2,2 0 0 1 5,7.5 Z",
        "M8,3 L12,7.5 L16,3",
        fill = "M10,11 L15,13.75 L10,16.5 Z",
    )
    val Movie = lineIcon(
        "Movie",
        "M5,4 H19 A2,2 0 0 1 21,6 V18 A2,2 0 0 1 19,20 H5 A2,2 0 0 1 3,18 V6 A2,2 0 0 1 5,4 Z",
        "M7,4 V20 M17,4 V20",
        "M3,8 H7 M3,12 H7 M3,16 H7 M17,8 H21 M17,12 H21 M17,16 H21",
    )
    val Series = lineIcon(
        "Series",
        "M7,3.5 H17 M5,6.5 H19",
        "M5,9.5 H19 A2,2 0 0 1 21,11.5 V18.5 A2,2 0 0 1 19,20.5 H5 A2,2 0 0 1 3,18.5 V11.5 A2,2 0 0 1 5,9.5 Z",
        fill = "M10,12.5 L14.5,15 L10,17.5 Z",
    )
    val Guide = lineIcon(
        "Guide",
        "M5,4 H19 A2,2 0 0 1 21,6 V18 A2,2 0 0 1 19,20 H5 A2,2 0 0 1 3,18 V6 A2,2 0 0 1 5,4 Z",
        "M3,9 H21 M3,14.5 H21 M8,9 V20 M14,9 V14.5",
    )
    val CatchUp = lineIcon(
        "CatchUp",
        "M4.2,13.5 A8,8 0 1 0 6.4,6.3",
        "M6.6,2.8 L6.4,6.3 L9.9,6.6",
        "M12,8 V12.5 L15,14.5",
    )
    val Heart = lineIcon(
        "Heart",
        "M12,20 C10,18.6 3,14 3,8.9 C3,6.2 5.1,4.3 7.5,4.3 C9.4,4.3 11,5.4 12,7 C13,5.4 14.6,4.3 16.5,4.3 C18.9,4.3 21,6.2 21,8.9 C21,14 14,18.6 12,20 Z",
    )
    val HeartFilled = filledIcon(
        "HeartFilled",
        "M12,20 C10,18.6 3,14 3,8.9 C3,6.2 5.1,4.3 7.5,4.3 C9.4,4.3 11,5.4 12,7 C13,5.4 14.6,4.3 16.5,4.3 C18.9,4.3 21,6.2 21,8.9 C21,14 14,18.6 12,20 Z",
    )
    val Search = lineIcon(
        "Search",
        "M17,10.5 A6.5,6.5 0 1 1 4,10.5 A6.5,6.5 0 1 1 17,10.5 Z",
        "M15.3,15.3 L20.5,20.5",
    )
    val Settings = lineIcon(
        "Settings",
        "M4,7 H8 M12,7 H20 M4,12 H14 M18,12 H20 M4,17 H6 M10,17 H20",
        "M12,7 A2,2 0 1 1 8,7 A2,2 0 1 1 12,7 Z",
        "M18,12 A2,2 0 1 1 14,12 A2,2 0 1 1 18,12 Z",
        "M10,17 A2,2 0 1 1 6,17 A2,2 0 1 1 10,17 Z",
    )
    val Refresh = lineIcon(
        "Refresh",
        "M19.8,13 A8,8 0 1 1 17.4,6.1",
        "M18.2,2.6 L17.6,6.4 L13.8,5.8",
    )
    val Play = filledIcon("Play", "M7.5,4.8 L19.5,12 L7.5,19.2 Z")
    val Check = lineIcon("Check", "M5,12.5 L10,17.5 L19.5,7")
    val Person = lineIcon(
        "Person",
        "M16,8 A4,4 0 1 1 8,8 A4,4 0 1 1 16,8 Z",
        "M4.5,20.5 C5.5,16.6 8.4,14.5 12,14.5 C15.6,14.5 18.5,16.6 19.5,20.5",
    )
    val Calendar = lineIcon(
        "Calendar",
        "M5,5.5 H19 A2,2 0 0 1 21,7.5 V18.5 A2,2 0 0 1 19,20.5 H5 A2,2 0 0 1 3,18.5 V7.5 A2,2 0 0 1 5,5.5 Z",
        "M3,10 H21 M8,3 V7 M16,3 V7",
    )
    val Plus = lineIcon("Plus", "M12,5 V19 M5,12 H19")
    val Wifi = lineIcon(
        "Wifi",
        "M2.5,9 A14,14 0 0 1 21.5,9",
        "M5.8,12.5 A9.3,9.3 0 0 1 18.2,12.5",
        "M9,16 A4.5,4.5 0 0 1 15,16",
        fill = "M13.2,19.2 A1.2,1.2 0 1 1 10.8,19.2 A1.2,1.2 0 1 1 13.2,19.2 Z",
    )
    val Warning = lineIcon(
        "Warning",
        "M12,3.5 L21.5,20 H2.5 Z",
        "M12,9.5 V14",
        fill = "M13.1,16.8 A1.1,1.1 0 1 1 10.9,16.8 A1.1,1.1 0 1 1 13.1,16.8 Z",
    )
    val Remote = lineIcon(
        "Remote",
        "M9,2.5 H15 A2.5,2.5 0 0 1 17.5,5 V19 A2.5,2.5 0 0 1 15,21.5 H9 A2.5,2.5 0 0 1 6.5,19 V5 A2.5,2.5 0 0 1 9,2.5 Z",
        "M14,8.5 A2,2 0 1 1 10,8.5 A2,2 0 1 1 14,8.5 Z",
        "M10,14 H14 M10,17 H14",
    )
    val Key = lineIcon(
        "Key",
        "M10,12 A4,4 0 1 1 2,12 A4,4 0 1 1 10,12 Z",
        "M10,12 H21 M17,12 V15.5 M20,12 V14.5",
    )
    val Audio = lineIcon(
        "Audio",
        "M4,9.5 H7.5 L12,5.5 V18.5 L7.5,14.5 H4 Z",
        "M15.5,9 A4,4 0 0 1 15.5,15 M18,6.5 A7.5,7.5 0 0 1 18,17.5",
    )
    val Subtitles = lineIcon(
        "Subtitles",
        "M5,5 H19 A2,2 0 0 1 21,7 V17 A2,2 0 0 1 19,19 H5 A2,2 0 0 1 3,17 V7 A2,2 0 0 1 5,5 Z",
        "M6.5,12.5 H10 M12.5,12.5 H17.5 M6.5,15.5 H14 M16,15.5 H17.5",
    )
    val List = lineIcon(
        "List",
        "M9,6.5 H20 M9,12 H20 M9,17.5 H20",
        fill = "M5.6,6.5 A1.3,1.3 0 1 1 3,6.5 A1.3,1.3 0 1 1 5.6,6.5 Z M5.6,12 A1.3,1.3 0 1 1 3,12 A1.3,1.3 0 1 1 5.6,12 Z M5.6,17.5 A1.3,1.3 0 1 1 3,17.5 A1.3,1.3 0 1 1 5.6,17.5 Z",
    )
    val Fullscreen = lineIcon(
        "Fullscreen",
        "M4,9 V4 H9 M15,4 H20 V9 M20,15 V20 H15 M9,20 H4 V15",
    )
    val Exit = lineIcon(
        "Exit",
        "M10,4 H6 A2,2 0 0 0 4,6 V18 A2,2 0 0 0 6,20 H10",
        "M14,8 L18,12 L14,16 M18,12 H9",
    )
    val Trash = lineIcon(
        "Trash",
        "M4,6.5 H20 M9,6.5 V4.5 H15 V6.5",
        "M6,6.5 L7,20 H17 L18,6.5",
    )
    val Info = lineIcon(
        "Info",
        "M21,12 A9,9 0 1 1 3,12 A9,9 0 1 1 21,12 Z",
        "M12,11 V17",
        fill = "M13.1,7.8 A1.1,1.1 0 1 1 10.9,7.8 A1.1,1.1 0 1 1 13.1,7.8 Z",
    )

    private fun lineIcon(name: String, vararg paths: String, fill: String? = null): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            paths.forEach { data ->
                addPath(
                    pathData = addPathNodes(data),
                    stroke = SolidColor(Color.White),
                    strokeLineWidth = 1.9f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
            if (fill != null) addPath(pathData = addPathNodes(fill), fill = SolidColor(Color.White))
        }.build()

    private fun filledIcon(name: String, path: String): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
            .addPath(pathData = addPathNodes(path), fill = SolidColor(Color.White))
            .build()
}
