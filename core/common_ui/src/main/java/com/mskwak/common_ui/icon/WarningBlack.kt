package com.mskwak.common_ui.icon

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import com.mskwak.common_ui.IconPack

// Material "warning_amber" 아웃라인
val IconPack.WarningBlack: ImageVector
    get() {
        if (_WarningBlack != null) {
            return _WarningBlack!!
        }
        _WarningBlack = ImageVector.Builder(
            name = "WarningBlack",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color.Black), pathFillType = PathFillType.EvenOdd) {
                // 바깥 삼각형과 안쪽 빈 삼각형
                moveTo(12f, 2f)
                lineTo(1f, 21f)
                horizontalLineTo(23f)
                close()
                moveTo(12f, 5.99f)
                lineTo(19.53f, 19f)
                horizontalLineTo(4.47f)
                close()
            }
            path(fill = SolidColor(Color.Black)) {
                // 느낌표
                moveTo(11f, 16f)
                horizontalLineTo(13f)
                verticalLineTo(18f)
                horizontalLineTo(11f)
                close()
                moveTo(11f, 10f)
                horizontalLineTo(13f)
                verticalLineTo(14f)
                horizontalLineTo(11f)
                close()
            }
        }.build()

        return _WarningBlack!!
    }

@Suppress("ObjectPropertyName")
private var _WarningBlack: ImageVector? = null
