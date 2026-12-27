package io.github.novimaksim.neopods.data.updates

import androidx.compose.runtime.Composable
import io.github.novimaksim.neopods.R
import io.github.novimaksim.neopods.presentation.screens.AirPodsSettingsScreenPreviewMaterial
import io.github.novimaksim.neopods.presentation.screens.EqualizerScreenPreviewApple
import io.github.novimaksim.neopods.presentation.screens.EqualizerScreenPreviewMaterial
import io.github.novimaksim.neopods.presentation.theme.DesignSystem
import io.github.novimaksim.neopods.presentation.theme.LocalDesignSystem

val update1_0_0 = listOf(
        UpdateItem(
            titleRes = R.string.material3e,
            descriptionRes = R.string.update_m3e_description,
            demoComposeable = @Composable {
                AirPodsSettingsScreenPreviewMaterial()
            }
        ),
        UpdateItem(
            titleRes = R.string.equalizer,
            descriptionRes = R.string.update_equalizer_description,
            demoComposeable = @Composable {
                when (LocalDesignSystem.current) {
                    DesignSystem.Apple -> {
                        EqualizerScreenPreviewApple()
                    }
                    DesignSystem.Material -> {
                        EqualizerScreenPreviewMaterial()
                    }
                }
            }
        ),
    )

val updates = update1_0_0
