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
}
