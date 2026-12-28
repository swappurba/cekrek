package com.photobooth.photobooth.domain.model

enum class LutSourceFormat {
    CUBE,
    PNG
}

data class LutFilter(
    val id: String,
    val name: String,
    val sourceFormat: LutSourceFormat,
    val gridSize: Int,
    val swatchColorsArgb: List<Int>,
    val dirPath: String
)

class Lut3D(
    val size: Int,
    val table: FloatArray
) {
    init {
        require(size in 2..65) { "Unsupported LUT grid size: $size" }
        require(table.size == size * size * size * 3) {
            "Invalid LUT table length: expected ${size * size * size * 3}, got ${table.size}"
        }
    }
}
