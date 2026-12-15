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

data class PlacedSticker(
    val id: String,
    val asset: StickerAsset,
    val normalizedX: Float = 0.5f,
    val normalizedY: Float = 0.25f,
    val normalizedSize: Float = 0.24f
)
