package com.nuvora.boost.core.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Ultra-lightweight custom vector icon set (< 10 KB bytecode) so we avoid bundling
 * the 12+ MB material-icons-extended artifact.
 */
object NuvoraIcons {

    private fun strokedIcon(name: String, block: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit): ImageVector {
        return ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
                pathBuilder = block
            )
        }.build()
    }

    val Dashboard: ImageVector by lazy {
        strokedIcon("Dashboard") {
            moveTo(4f, 4f); lineTo(10f, 4f); lineTo(10f, 11f); lineTo(4f, 11f); close()
            moveTo(14f, 4f); lineTo(20f, 4f); lineTo(20f, 8f); lineTo(14f, 8f); close()
            moveTo(14f, 12f); lineTo(20f, 12f); lineTo(20f, 20f); lineTo(14f, 20f); close()
            moveTo(4f, 15f); lineTo(10f, 15f); lineTo(10f, 20f); lineTo(4f, 20f); close()
        }
    }

    val Ram: ImageVector by lazy {
        strokedIcon("Ram") {
            moveTo(3f, 8f); lineTo(21f, 8f); lineTo(21f, 16f); lineTo(3f, 16f); close()
            moveTo(7f, 11f); lineTo(7f, 13f)
            moveTo(12f, 11f); lineTo(12f, 13f)
            moveTo(17f, 11f); lineTo(17f, 13f)
            moveTo(6f, 16f); lineTo(6f, 19f)
            moveTo(10f, 16f); lineTo(10f, 19f)
            moveTo(14f, 16f); lineTo(14f, 19f)
            moveTo(18f, 16f); lineTo(18f, 19f)
        }
    }

    val Storage: ImageVector by lazy {
        strokedIcon("Storage") {
            moveTo(4f, 6f); lineTo(20f, 6f); lineTo(20f, 18f); lineTo(4f, 18f); close()
            moveTo(4f, 12f); lineTo(20f, 12f)
            moveTo(8f, 9f); lineTo(8.1f, 9f)
            moveTo(8f, 15f); lineTo(8.1f, 15f)
        }
    }

    val Battery: ImageVector by lazy {
        strokedIcon("Battery") {
            moveTo(6f, 7f); lineTo(17f, 7f); lineTo(17f, 17f); lineTo(6f, 17f); close()
            moveTo(17f, 10f); lineTo(19.5f, 10f); lineTo(19.5f, 14f); lineTo(17f, 14f)
            moveTo(10f, 10f); lineTo(10f, 14f)
            moveTo(13f, 10f); lineTo(13f, 14f)
        }
    }

    val Apps: ImageVector by lazy {
        strokedIcon("Apps") {
            moveTo(5f, 5f); lineTo(9f, 5f); lineTo(9f, 9f); lineTo(5f, 9f); close()
            moveTo(15f, 5f); lineTo(19f, 5f); lineTo(19f, 9f); lineTo(15f, 9f); close()
            moveTo(5f, 15f); lineTo(9f, 15f); lineTo(9f, 19f); lineTo(5f, 19f); close()
            moveTo(15f, 15f); lineTo(19f, 15f); lineTo(19f, 19f); lineTo(15f, 19f); close()
        }
    }

    val Gaming: ImageVector by lazy {
        strokedIcon("Gaming") {
            moveTo(5f, 9f); lineTo(19f, 9f); lineTo(21f, 16f); lineTo(17f, 18f)
            lineTo(14.5f, 15f); lineTo(9.5f, 15f); lineTo(7f, 18f); lineTo(3f, 16f); close()
            moveTo(8f, 11f); lineTo(8f, 13f)
            moveTo(7f, 12f); lineTo(9f, 12f)
            moveTo(16f, 11.5f); lineTo(16.1f, 11.5f)
            moveTo(17.5f, 13f); lineTo(17.6f, 13f)
        }
    }

    val Analyzer: ImageVector by lazy {
        strokedIcon("Analyzer") {
            moveTo(3f, 12f); lineTo(7f, 12f); lineTo(10f, 5f); lineTo(14f, 19f); lineTo(17f, 12f); lineTo(21f, 12f)
        }
    }

    val History: ImageVector by lazy {
        strokedIcon("History") {
            moveTo(4f, 12f); lineTo(6.5f, 7f); lineTo(12f, 4.5f); lineTo(17.5f, 7f)
            lineTo(20f, 12f); lineTo(17.5f, 17f); lineTo(12f, 19.5f); lineTo(6.5f, 17f)
            moveTo(12f, 8f); lineTo(12f, 12.5f); lineTo(15.5f, 14.5f)
        }
    }

    val Settings: ImageVector by lazy {
        strokedIcon("Settings") {
            moveTo(4f, 7f); lineTo(20f, 7f)
            moveTo(4f, 12f); lineTo(20f, 12f)
            moveTo(4f, 17f); lineTo(20f, 17f)
            moveTo(9f, 5f); lineTo(9f, 9f)
            moveTo(15f, 10f); lineTo(15f, 14f)
            moveTo(11f, 15f); lineTo(11f, 19f)
        }
    }

    val Bolt: ImageVector by lazy {
        strokedIcon("Bolt") {
            moveTo(13f, 3f); lineTo(5f, 14f); lineTo(12f, 14f); lineTo(11f, 21f); lineTo(19f, 10f); lineTo(12f, 10f); close()
        }
    }

    val Scan: ImageVector by lazy {
        strokedIcon("Scan") {
            moveTo(4f, 8f); lineTo(4f, 4f); lineTo(8f, 4f)
            moveTo(16f, 4f); lineTo(20f, 4f); lineTo(20f, 8f)
            moveTo(20f, 16f); lineTo(20f, 20f); lineTo(16f, 20f)
            moveTo(8f, 20f); lineTo(4f, 20f); lineTo(4f, 16f)
            moveTo(7f, 12f); lineTo(17f, 12f)
        }
    }

    val Delete: ImageVector by lazy {
        strokedIcon("Delete") {
            moveTo(5f, 7f); lineTo(19f, 7f)
            moveTo(9f, 7f); lineTo(9f, 4f); lineTo(15f, 4f); lineTo(15f, 7f)
            moveTo(7f, 7f); lineTo(8f, 20f); lineTo(16f, 20f); lineTo(17f, 7f)
            moveTo(10.5f, 11f); lineTo(10.5f, 16.5f)
            moveTo(13.5f, 11f); lineTo(13.5f, 16.5f)
        }
    }

    val ArrowBack: ImageVector by lazy {
        strokedIcon("ArrowBack") {
            moveTo(19f, 12f); lineTo(5f, 12f)
            moveTo(11f, 6f); lineTo(5f, 12f); lineTo(11f, 18f)
        }
    }

    val ChevronRight: ImageVector by lazy {
        strokedIcon("ChevronRight") {
            moveTo(9f, 6f); lineTo(15f, 12f); lineTo(9f, 18f)
        }
    }

    val Check: ImageVector by lazy {
        strokedIcon("Check") {
            moveTo(5f, 12.5f); lineTo(10f, 17.5f); lineTo(19f, 7.5f)
        }
    }

    val Folder: ImageVector by lazy {
        strokedIcon("Folder") {
            moveTo(3f, 6f); lineTo(9.5f, 6f); lineTo(11.5f, 8.5f); lineTo(21f, 8.5f); lineTo(21f, 19f); lineTo(3f, 19f); close()
        }
    }

    val Smartphone: ImageVector by lazy {
        strokedIcon("Smartphone") {
            moveTo(7f, 3f); lineTo(17f, 3f); lineTo(17f, 21f); lineTo(7f, 21f); close()
            moveTo(11.9f, 17.5f); lineTo(12.1f, 17.5f)
        }
    }

    val Sun: ImageVector by lazy {
        strokedIcon("Sun") {
            moveTo(12f, 8f); lineTo(14.8f, 9.2f); lineTo(16f, 12f); lineTo(14.8f, 14.8f)
            lineTo(12f, 16f); lineTo(9.2f, 14.8f); lineTo(8f, 12f); lineTo(9.2f, 9.2f); close()
            moveTo(12f, 2.5f); lineTo(12f, 4.5f)
            moveTo(12f, 19.5f); lineTo(12f, 21.5f)
            moveTo(2.5f, 12f); lineTo(4.5f, 12f)
            moveTo(19.5f, 12f); lineTo(21.5f, 12f)
            moveTo(5.3f, 5.3f); lineTo(6.7f, 6.7f)
            moveTo(17.3f, 17.3f); lineTo(18.7f, 18.7f)
            moveTo(18.7f, 5.3f); lineTo(17.3f, 6.7f)
            moveTo(6.7f, 17.3f); lineTo(5.3f, 18.7f)
        }
    }

    val Moon: ImageVector by lazy {
        strokedIcon("Moon") {
            moveTo(19.5f, 14.5f)
            curveTo(18.3f, 15.1f, 16.9f, 15.4f, 15.5f, 15.4f)
            curveTo(10.8f, 15.4f, 7f, 11.6f, 7f, 6.9f)
            curveTo(7f, 5.5f, 7.3f, 4.1f, 7.9f, 2.9f)
            curveTo(4.8f, 4.4f, 2.8f, 7.6f, 2.8f, 11.3f)
            curveTo(2.8f, 16.5f, 7f, 20.7f, 12.2f, 20.7f)
            curveTo(15.9f, 20.7f, 19.1f, 18.6f, 20.6f, 15.5f)
            close()
        }
    }

    val Thermometer: ImageVector by lazy {
        strokedIcon("Thermometer") {
            moveTo(10f, 4f); lineTo(14f, 4f); lineTo(14f, 13.5f)
            lineTo(15.8f, 15.5f); lineTo(15.5f, 18.5f); lineTo(12f, 20.5f)
            lineTo(8.5f, 18.5f); lineTo(8.2f, 15.5f); lineTo(10f, 13.5f); close()
            moveTo(12f, 9f); lineTo(12f, 16f)
        }
    }

    val Pause: ImageVector by lazy {
        strokedIcon("Pause") {
            moveTo(9f, 5f); lineTo(9f, 19f)
            moveTo(15f, 5f); lineTo(15f, 19f)
        }
    }

    val Play: ImageVector by lazy {
        strokedIcon("Play") {
            moveTo(7f, 5f); lineTo(19f, 12f); lineTo(7f, 19f); close()
        }
    }

    val Stop: ImageVector by lazy {
        strokedIcon("Stop") {
            moveTo(6f, 6f); lineTo(18f, 6f); lineTo(18f, 18f); lineTo(6f, 18f); close()
        }
    }

    val Shield: ImageVector by lazy {
        strokedIcon("Shield") {
            moveTo(12f, 3f); lineTo(19f, 6f); lineTo(19f, 12f)
            curveTo(19f, 16.2f, 16f, 19.6f, 12f, 21f)
            curveTo(8f, 19.6f, 5f, 16.2f, 5f, 12f)
            lineTo(5f, 6f); close()
        }
    }
}
