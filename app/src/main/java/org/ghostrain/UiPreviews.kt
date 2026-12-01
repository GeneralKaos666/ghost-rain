// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

/**
 * Compose previews for the stateless settings pieces. Screens read
 * [MatrixDataStore], so they cannot render in a preview — only controls that
 * take their state as arguments are previewed here.
 */

@Composable
private fun PreviewColumn(content: @Composable () -> Unit) {
    Column(
            modifier = Modifier.fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(16.dp)
    ) { content() }
}

@Preview(name = "Sliders", showBackground = true, widthDp = 360)
@Composable
private fun SlidersPreview() {
    GhostRainTheme(darkTheme = false) {
        PreviewColumn {
            HudSlider(label = "Scale", value = 100, min = 50, max = 200, suffix = "%") {}
            XmbFloatSlider(
                    label = "Saturation",
                    value = 0.5f,
                    min = 0f,
                    max = 1f,
                    step = 0.01f,
                    decimals = 2,
                    onValue = {}
            )
        }
    }
}

@Preview(name = "Sliders (dark)", showBackground = true, widthDp = 360)
@Composable
private fun SlidersDarkPreview() {
    GhostRainTheme(darkTheme = true) {
        PreviewColumn {
            HudSlider(label = "Scale", value = 100, min = 50, max = 200, suffix = "%") {}
        }
    }
}

@Preview(name = "Hue bar", showBackground = true, widthDp = 360)
@Composable
private fun HueBarPreview() {
    GhostRainTheme(darkTheme = false) {
        PreviewColumn { HueBar(hue = 140, onHue = {}) }
    }
}

@Preview(name = "XMB tint picker", showBackground = true, widthDp = 360)
@Composable
private fun XmbTintPickerPreview() {
    GhostRainTheme(darkTheme = false) {
        PreviewColumn {
            XmbTintPicker(red = 120, green = 200, blue = 255, onColor = { _, _, _ -> })
        }
    }
}

@Preview(name = "Theme type scale", showBackground = true, widthDp = 360)
@Composable
private fun TypeScalePreview() {
    GhostRainTheme(darkTheme = true) {
        PreviewColumn {
            Text("headlineSmall", style = MaterialTheme.typography.headlineSmall)
            Text("titleMedium", style = MaterialTheme.typography.titleMedium)
            Text("bodyMedium", style = MaterialTheme.typography.bodyMedium)
            Text("labelMedium", style = MaterialTheme.typography.labelMedium)
        }
    }
}
