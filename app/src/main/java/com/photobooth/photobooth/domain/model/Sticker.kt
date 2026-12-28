package com.photobooth.photobooth.domain.model

enum class StickerAsset(val fileName: String) {
    CROWN("crown.png"),
    GLASSES("glasses.png"),
    HEART("heart.png"),
    STAR("star.png"),
    PARTY_HAT("party_hat.png");

    val assetPath: String
        get() = "stickers/$fileName"

    val coilModel: String
        get() = "file:///android_asset/$assetPath"
}

data class StickerOption(
    val id: String,
    val label: String,
    val sourceUri: String,
    val coilModel: Any,
    val isBundled: Boolean,
    val dirPath: String = ""
)

data class PlacedSticker(
    val id: String,
    val asset: StickerAsset? = null,
    val sourceUri: String = asset?.let { "asset:${it.assetPath}" }.orEmpty(),
    val coilModel: Any = asset?.coilModel ?: "",
    val normalizedX: Float = 0.5f,
    val normalizedY: Float = 0.25f,
    val normalizedSize: Float = 0.24f
) {
    fun resolvedSourceUri(): String = sourceUri.ifBlank {
        asset?.let { "asset:${it.assetPath}" }.orEmpty()
    }
}
