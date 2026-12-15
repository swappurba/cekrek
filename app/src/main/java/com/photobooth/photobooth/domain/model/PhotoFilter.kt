package com.photobooth.photobooth.domain.model

import android.graphics.ColorMatrix

enum class PhotoFilter {
    NONE,
    GRAYSCALE,
    WARM,
    COOL,
    VINTAGE;

    fun toColorMatrix(): ColorMatrix? {
        return when (this) {
            NONE -> null
            GRAYSCALE -> ColorMatrix().apply { setSaturation(0f) }
            WARM -> ColorMatrix(
                floatArrayOf(
                    1.12f, 0f, 0f, 0f, 12f,
                    0f, 1.03f, 0f, 0f, 6f,
                    0f, 0f, 0.88f, 0f, -8f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            COOL -> ColorMatrix(
                floatArrayOf(
                    0.90f, 0f, 0f, 0f, -6f,
                    0f, 1.02f, 0f, 0f, 4f,
                    0f, 0f, 1.15f, 0f, 14f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            VINTAGE -> ColorMatrix(
                floatArrayOf(
                    0.393f, 0.769f, 0.189f, 0f, 8f,
                    0.349f, 0.686f, 0.168f, 0f, 4f,
                    0.272f, 0.534f, 0.131f, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        }
    }
}
