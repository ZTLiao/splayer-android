package com.splayer.android.ui.screens

import androidx.compose.foundation.background
import com.splayer.android.util.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.splayer.android.di.AppContainer
import com.splayer.android.dsp.Equalizer
import com.splayer.android.dsp.LevelMeter
import com.splayer.android.playback.ProAudioState
import com.splayer.android.ui.components.BackButton

/**
 * 专业音频工作台：10 段参量 EQ、响度归一化、软限幅、精细变调，
 * 以及来自 PCM 旁路的实时峰值 / RMS / BPM / 调性分析。
 */
@Composable
fun ProAudioScreen(container: AppContainer, onBack: () -> Unit) {
    val settings by container.settings.settings.collectAsState()
    val stats by ProAudioState.stats.collectAsState()
    val pitch by container.player.pitch.collectAsState()
    val gains = remember(settings.eqGains) { Equalizer.decode(settings.eqGains) }

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BackButton(onBack)
                Text("专业音频工作台", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
        }

        // 实时分析
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text("实时分析", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer8()
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("L", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        LevelBar(LevelMeter.toScale(stats.peak), MaterialTheme.colorScheme.primary)
                        Text(String.format("%.0f", Equalizer.gainToDb(stats.peak)) + " dB", style = MaterialTheme.typography.labelSmall)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("R", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary)
                        LevelBar(LevelMeter.toScale(stats.rms), MaterialTheme.colorScheme.secondary)
                        Text(String.format("%.0f", Equalizer.gainToDb(stats.rms)) + " dB", style = MaterialTheme.typography.labelSmall)
                    }
                    Spacer8()
                    Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        Text("BPM  ${if (stats.bpm > 0) String.format("%.0f", stats.bpm) else "--"}")
                        Text("调性  ${stats.key.ifBlank { "--" }}")
                        Text("增益  ${String.format("%+.1f", stats.gainDb)} dB")
                    }
                }
            }
        }

        // 精细变调
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text("精细变调", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("${String.format("%+.1f", pitch)} 半音 · ${String.format("%+.0f", pitch * 100)} 音分", style = MaterialTheme.typography.bodySmall)
                    Slider(
                        value = pitch,
                        onValueChange = { container.player.setPitchFine(it) },
                        valueRange = -12f..12f,
                        steps = 239
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(-12, -5, 0, 5, 12).forEach { v ->
                            com.splayer.android.ui.theme.TextButton(
                                onClick = { container.player.setPitch(v) },
                                modifier = Modifier.weight(1f),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 2.dp)
                            ) {
                                Text(if (v == 0) "原调" else "${if (v > 0) "+" else ""}$v", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }

        // EQ
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("10 段参量均衡器", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Switch(checked = settings.eqEnabled, onCheckedChange = {
                            container.settings.update { s -> s.copy(eqEnabled = it) }
                        })
                    }
                    Text(Equalizer.matchPreset(gains), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Spacer8()
                    gains.forEachIndexed { index, gain ->
                        Column {
                            Text("${formatHz(Equalizer.BAND_FREQUENCIES[index])}  ${if (gain > 0) "+" else ""}${String.format("%.1f", gain)} dB", style = MaterialTheme.typography.labelSmall)
                            Slider(
                                value = gain,
                                onValueChange = { value ->
                                    val next = gains.copyOf()
                                    next[index] = value
                                    container.settings.update { s -> s.copy(eqGains = Equalizer.encode(next), eqEnabled = true) }
                                },
                                valueRange = -12f..12f,
                                steps = 47
                            )
                        }
                    }
                    Spacer8()
                    Text("预设", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Equalizer.PRESETS.keys.take(5).forEach { name ->
                            Button(onClick = {
                                container.settings.update { s ->
                                    s.copy(eqGains = Equalizer.encode(Equalizer.preset(name)), eqEnabled = true)
                                }
                            }, modifier = Modifier.weight(1f)) { Text(name, style = MaterialTheme.typography.labelSmall) }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Equalizer.PRESETS.keys.drop(5).forEach { name ->
                            Button(onClick = {
                                container.settings.update { s ->
                                    s.copy(eqGains = Equalizer.encode(Equalizer.preset(name)), eqEnabled = true)
                                }
                            }, modifier = Modifier.weight(1f)) { Text(name, style = MaterialTheme.typography.labelSmall) }
                        }
                    }
                }
            }
        }

        // 响度与限幅
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("响度归一化（EBU R128 目标）", modifier = Modifier.weight(1f))
                        Switch(checked = settings.volumeNormalization, onCheckedChange = {
                            container.settings.update { s -> s.copy(volumeNormalization = it) }
                        })
                    }
                    Text("目标 ${String.format("%.0f", settings.targetLufs)} LUFS", style = MaterialTheme.typography.labelSmall)
                    Slider(
                        value = settings.targetLufs,
                        onValueChange = { container.settings.update { s -> s.copy(targetLufs = it) } },
                        valueRange = -23f..-9f,
                        steps = 13
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("软限幅（防削波）", modifier = Modifier.weight(1f))
                        Switch(checked = settings.limiterEnabled, onCheckedChange = {
                            container.settings.update { s -> s.copy(limiterEnabled = it) }
                        })
                    }
                }
            }
        }

        item { Text("音频链：10 段 EQ → 响度归一化 → 软限幅 → PCM 分析。变调使用原生 Sonic，不改变缓冲帧数。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
private fun Spacer8() = Box(Modifier.height(8.dp))

@Composable
private fun LevelBar(value: Float, color: androidx.compose.ui.graphics.Color) {
    Box(
        Modifier.height(12.dp).width(180.dp).clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.outlineVariant)
    ) {
        Box(
            Modifier.fillMaxWidth(value.coerceIn(0f, 1f)).height(12.dp)
                .clip(RoundedCornerShape(6.dp)).background(color)
        )
    }
}

private fun formatHz(hz: Double): String = if (hz >= 1000) "${(hz / 1000).toInt()}k" else hz.toInt().toString()
