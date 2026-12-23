package io.github.hankhali.mytv.ui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import io.github.hankhali.mytv.player.TrackOption
import io.github.hankhali.mytv.ui.components.AppButton
import io.github.hankhali.mytv.ui.components.ListItemCard
import io.github.hankhali.mytv.ui.theme.Brand
import kotlinx.coroutines.delay

/** Pick an audio or subtitle track. Back closes it without changing anything. */
@Composable
fun TrackDialog(
    title: String,
    options: List<TrackOption>,
    allowOff: Boolean,
    onSelect: (TrackOption?) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        val firstFocus = remember { FocusRequester() }
        Surface(
            shape = RoundedCornerShape(24.dp),
            colors = SurfaceDefaults.colors(containerColor = Brand.Surface),
        ) {
            Column(Modifier.width(480.dp).padding(28.dp)) {
                Text(title, style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(16.dp))
                if (options.isEmpty() && !allowOff) {
                    Text("This channel only has one choice.", style = MaterialTheme.typography.bodyLarge, color = Brand.TextSecondary)
                    Spacer(Modifier.height(16.dp))
                    AppButton("Close", onDismiss, Modifier.focusRequester(firstFocus), primary = true)
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        contentPadding = PaddingValues(4.dp),
                    ) {
                        if (allowOff) {
                            item {
                                ListItemCard(
                                    onClick = { onSelect(null) },
                                    selected = options.none { it.selected },
                                    modifier = Modifier.fillMaxWidth().focusRequester(firstFocus),
                                ) {
                                    OptionText("Off", options.none { it.selected })
                                }
                            }
                        }
                        itemsIndexed(options) { index, option ->
                            ListItemCard(
                                onClick = { onSelect(option) },
                                selected = option.selected,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(if (!allowOff && index == 0) Modifier.focusRequester(firstFocus) else Modifier),
                            ) {
                                OptionText(option.label, option.selected)
                            }
                        }
                    }
                }
            }
        }
        LaunchedEffect(Unit) {
            delay(60)
            runCatching { firstFocus.requestFocus() }
        }
    }
}

@Composable
private fun OptionText(label: String, selected: Boolean) {
    Text(
        (if (selected) "✓  " else "    ") + label,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
    )
}
