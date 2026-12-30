package de.ossilampe.notizcopilot.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Dieselben Linien-Icons wie im Container (static/basis.js), dazu einige nur für die App. */
private val PATHS = mapOf(
    "menu" to "M5 6.5h14M5 12h9M5 17.5h14",
    "search" to "M17 11a6 6 0 1 1-12 0 6 6 0 0 1 12 0zM15.3 15.3l4.7 4.7",
    "plus" to "M12 5.400v13.200M5.400 12h13.200",
    "close" to "M6.8 6.8l10.4 10.4M17.2 6.8L6.8 17.2",
    "notiz" to "M5 4h14v10l-5 6H5zM19 14h-5v6M8.500 8.500h7M8.500 12h4",
    "liste" to "M4 6.500l1.500 1.500L8.500 5M4 15.500L5.500 17l3-3M12 7h8M12 16h8",
    "korb" to "M3.500 10h17l-2 9h-13zM8 10l3-5.500M16 10l-3-5.500M9.500 13v3M14.500 13v3",
    "mehr" to "M12 5.500v.200M12 11.900v.200M12 18.300v.200",
    "due" to "M4.500 6h15v13.500h-15zM4.500 10.500h15M8.500 3.500V7M15.500 3.500V7",
    "archive" to "M4 5h16v4.500H4zM5.500 9.500V19h13V9.500M10 13h4",
    "pin" to "M9 4h6l-.8 6 3.300 3.500h-11L9.800 10zM12 13.500V20",
    "trash" to "M5 7h14M9.500 7V4.500h5V7M7 7l1 12.500h8L17 7",
    "restore" to "M8.500 5L4.500 9l4 4M4.500 9H14a5 5 0 0 1 0 10H9",
    "eye" to "M3 12c5-7.500 13-7.500 18 0-5 7.500-13 7.500-18 0zM12 9.500a2.500 2.500 0 1 0 0 5 2.500 2.500 0 0 0 0-5",
    "link" to "M10.500 7.500l2-2a4.200 4.200 0 0 1 6 6l-2 2M13.500 16.500l-2 2a4.200 4.200 0 0 1-6-6l2-2M9.300 14.700l5.400-5.400",
    "todo" to "M4.500 4.500h15v15h-15zM8 12.200l2.800 2.800L16 9.300",
    "uhr" to "M20 12a8 8 0 1 1-16 0 8 8 0 0 1 16 0zM12 7.200V12l3.200 2.200",
    "stern" to "M12 4l2.400 5.300 5.600.6-4.200 3.900 1.200 5.700-5-2.900-5 2.900 1.200-5.700L4 9.900l5.600-.6z",
    "stift" to "M5 19l1-4L15.500 5.500l3 3L9 18zM13.300 7.700l3 3",
    "start" to "M4 11.500L12 4.800l8 6.700M6.300 9.800v9.400h11.400V9.800",
    "regler" to "M4 7.500h8M16.500 7.500H20M4 16.500h3.500M12 16.500h8M12 5.300h4.500v4.400H12zM7.500 14.300H12v4.400H7.500z",
    "links" to "M14.500 6l-6 6 6 6",
    "rechts" to "M9.500 6l6 6-6 6",
    "immer" to "M5 11V8.500h12.500L15 6M19 13v2.500H6.500L9 18",
    "help" to "M20 12a8 8 0 1 1-16 0 8 8 0 0 1 16 0zM9.600 9.700a2.500 2.500 0 1 1 3.500 2.300c-.8.4-1.100.8-1.100 1.700M12 16.400v.2",
    "info" to "M20 12a8 8 0 1 1-16 0 8 8 0 0 1 16 0zM12 11.300v5M12 7.800v.2",
    "lock" to "M6 10.500h12V20H6zM8.500 10.500V8a3.500 3.500 0 0 1 7 0v2.500",
    "heart" to "M12 19.500l-7-7a4.300 4.300 0 0 1 7-4.800 4.300 4.300 0 0 1 7 4.800z",
    "offline" to "M5 5l14 14M7.500 17.500h9.700M9.300 8.200A5 5 0 0 1 17 11.500a3.200 3.200 0 0 1 2.300 5M6.800 11.300a3.200 3.200 0 0 0 .7 6.200",
    "check" to "M5 12.500l4.500 4.500L19 7.500",
    "world" to "M20 12a8 8 0 1 1-16 0 8 8 0 0 1 16 0zM4.500 12h15M12 4.200c-4 5-4 10.600 0 15.600 4-5 4-10.600 0-15.600",
)

private val cache = HashMap<Pair<String, Boolean>, ImageVector>()

fun iconVector(name: String, filled: Boolean = false): ImageVector = cache.getOrPut(name to filled) {
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).addPath(
        addPathNodes(PATHS.getValue(name)), stroke = SolidColor(Color.Black), strokeLineWidth = 1.7f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
        fill = if (filled) SolidColor(Color.Black) else null,
    ).build()
}
