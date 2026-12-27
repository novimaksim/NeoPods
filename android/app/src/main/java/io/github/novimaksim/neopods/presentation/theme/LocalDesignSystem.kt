package io.github.novimaksim.neopods.presentation.theme

import androidx.compose.runtime.compositionLocalOf

enum class DesignSystem {
    Apple,
    Material
}

val LocalDesignSystem = compositionLocalOf {
    DesignSystem.Apple
}
