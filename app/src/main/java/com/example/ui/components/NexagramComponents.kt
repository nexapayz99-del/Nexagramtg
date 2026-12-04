package com.example.ui.components

import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalNexagramColors
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.delay

@Composable
fun NexagramSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    badge: String? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(14.dp)
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.primary),
            )
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                ),
                color = MaterialTheme.colorScheme.primary,
            )
        }
        if (badge != null) {
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)),
            ) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                )
            }
        }
    }
}

@Composable
fun NexagramCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    content: @Composable () -> Unit,
) {
    val ext = LocalNexagramColors.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = containerColor,
        tonalElevation = 2.dp,
        shadowElevation = 1.dp,
        border = BorderStroke(1.dp, ext.silverHairline),
    ) {
        content()
    }
}

@Composable
fun StatusPill(
    label: String,
    dotColor: Color,
    modifier: Modifier = Modifier,
    containerColor: Color = dotColor.copy(alpha = 0.14f),
    contentColor: Color = dotColor,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = containerColor,
        border = BorderStroke(1.dp, dotColor.copy(alpha = 0.32f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = contentColor,
            )
        }
    }
}

@Composable
fun IconBadge(
    icon: ImageVector,
    contentDescription: String?,
    tint: Color = MaterialTheme.colorScheme.primary,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(40.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(containerColor),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
fun MetricColumn(
    value: String,
    label: String,
    valueColor: Color = Color.White,
    labelColor: Color = Color(0xFFC8D7F2),
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            color = valueColor,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = labelColor,
        )
    }
}

private val AvatarGradients = listOf(
    listOf(Color(0xFF14359A), Color(0xFF2F6BF0)), // Royal Cobalt
    listOf(Color(0xFF0E7490), Color(0xFF22B8CF)), // Ocean Cyan
    listOf(Color(0xFF4F46E5), Color(0xFF818CF8)), // Sapphire Indigo
    listOf(Color(0xFF0F766E), Color(0xFF14B8A6)), // Emerald Teal
    listOf(Color(0xFF6D28D9), Color(0xFFA78BFA)), // Amethyst
    listOf(Color(0xFF9D174D), Color(0xFFEC4899)), // Ruby Rose
    listOf(Color(0xFFB45309), Color(0xFFF59E0B)), // Burnished Gold
)

@Composable
fun TelegramAvatar(
    title: String,
    localFilePath: String?,
    size: Dp = 46.dp,
    modifier: Modifier = Modifier,
) {
    val initials = remember(title) {
        title.trim()
            .split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercaseChar().toString() }
            .ifBlank { "N" }
    }

    val gradientColors = remember(title) {
        val idx = abs(title.trim().lowercase().hashCode()) % AvatarGradients.size
        AvatarGradients[idx]
    }

    val hasValidFile = remember(localFilePath) {
        !localFilePath.isNullOrBlank() && File(localFilePath).exists()
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(Brush.linearGradient(colors = gradientColors)),
        contentAlignment = Alignment.Center,
    ) {
        if (hasValidFile) {
            AsyncImage(
                model = File(localFilePath!!),
                contentDescription = "$title avatar",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                text = initials,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
            )
        }
    }
}

/**
 * Upgraded NEXAGRAM inline audio & voice note player featuring:
 * - Play/Pause toggle with real Android MediaPlayer
 * - Live waveform progress bars
 * - 1x -> 1.5x -> 2x playback speed control (supported on all Android 7.0+ / API 24+ devices)
 */
@Composable
fun InlineAudioPlayer(
    localPath: String,
    label: String,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    var isPlaying by remember(localPath) { mutableStateOf(false) }
    var playbackSpeed by remember(localPath) { mutableFloatStateOf(1.0f) }
    var progressFraction by remember(localPath) { mutableFloatStateOf(0f) }
    var currentSec by remember(localPath) { mutableIntStateOf(0) }
    var totalSec by remember(localPath) { mutableIntStateOf(0) }
    val playerHolder = remember(localPath) { arrayOfNulls<MediaPlayer>(1) }

    val waveformHeights = remember(localPath) {
        val seed = abs(localPath.hashCode())
        List(18) { i ->
            val v = ((seed + i * 37) % 100) / 100f
            (0.28f + v * 0.72f)
        }
    }

    fun applySpeed(mp: MediaPlayer, speed: Float) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching {
                val params = mp.playbackParams
                params.speed = speed
                mp.playbackParams = params
            }
        }
    }

    LaunchedEffect(isPlaying, localPath) {
        while (isPlaying) {
            val mp = playerHolder[0]
            if (mp != null) {
                runCatching {
                    val dur = mp.duration.coerceAtLeast(1)
                    val pos = mp.currentPosition.coerceIn(0, dur)
                    progressFraction = pos.toFloat() / dur.toFloat()
                    currentSec = pos / 1000
                    totalSec = dur / 1000
                }
            }
            delay(180L)
        }
    }

    DisposableEffect(localPath) {
        onDispose {
            playerHolder[0]?.let { mp ->
                runCatching { if (mp.isPlaying) mp.stop() }
                runCatching { mp.release() }
            }
            playerHolder[0] = null
        }
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(tint.copy(alpha = 0.12f))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Surface(
            shape = CircleShape,
            color = tint.copy(alpha = 0.18f),
            modifier = Modifier.size(38.dp),
        ) {
            IconButton(
                onClick = {
                    if (isPlaying) {
                        runCatching { playerHolder[0]?.pause() }
                        isPlaying = false
                    } else {
                        val existing = playerHolder[0]
                        if (existing != null) {
                            runCatching {
                                applySpeed(existing, playbackSpeed)
                                existing.start()
                                isPlaying = true
                            }
                        } else {
                            runCatching {
                                val mp = MediaPlayer().apply {
                                    setDataSource(localPath)
                                    setOnCompletionListener {
                                        isPlaying = false
                                        progressFraction = 0f
                                        currentSec = 0
                                    }
                                    prepare()
                                    totalSec = (duration / 1000).coerceAtLeast(1)
                                    applySpeed(this, playbackSpeed)
                                    start()
                                }
                                playerHolder[0] = mp
                                isPlaying = true
                            }
                        }
                    }
                },
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (isPlaying) "Pause audio" else "Play audio",
                    tint = tint,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.5.dp),
            ) {
                waveformHeights.forEachIndexed { idx, h ->
                    val barFrac = idx.toFloat() / waveformHeights.size.toFloat()
                    val active = barFrac <= progressFraction
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height((18f * h).dp)
                            .clip(RoundedCornerShape(50))
                            .background(if (active) tint else tint.copy(alpha = 0.30f)),
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (isPlaying && totalSec > 0) {
                        "${formatMmSs(currentSec)} / ${formatMmSs(totalSec)}"
                    } else {
                        label
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = tint.copy(alpha = 0.88f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // 1x -> 1.5x -> 2x Speed Pill
        val speedLabel = when (playbackSpeed) {
            1.5f -> "1.5x"
            2.0f -> "2x"
            else -> "1x"
        }
        Surface(
            shape = RoundedCornerShape(50),
            color = tint.copy(alpha = 0.20f),
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .clickable {
                    val nextSpeed = when (playbackSpeed) {
                        1.0f -> 1.5f
                        1.5f -> 2.0f
                        else -> 1.0f
                    }
                    playbackSpeed = nextSpeed
                    playerHolder[0]?.let { mp ->
                        if (isPlaying) applySpeed(mp, nextSpeed)
                    }
                },
        ) {
            Text(
                text = speedLabel,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontFamily = JetBrainsMonoFontFamily,
                ),
                color = tint,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}

private fun formatMmSs(totalSec: Int): String {
    val m = totalSec / 60
    val s = totalSec % 60
    return String.format(Locale.US, "%d:%02d", m, s)
}

@Composable
fun FullScreenImageViewerDialog(
    localPath: String,
    title: String,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            AsyncImage(
                model = File(localPath),
                contentDescription = title,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(Color(0x99000000))
                    .padding(horizontal = 12.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Close image viewer",
                        tint = Color.White,
                    )
                }
            }
        }
    }
}

@Composable
fun VideoPlayerDialog(
    localPath: String,
    title: String,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            AndroidView(
                factory = { ctx ->
                    VideoView(ctx).apply {
                        val controller = MediaController(ctx)
                        controller.setAnchorView(this)
                        setMediaController(controller)
                        setVideoURI(Uri.fromFile(File(localPath)))
                        setOnPreparedListener { start() }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.Center),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(Color(0x99000000))
                    .padding(horizontal = 12.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Close video player",
                        tint = Color.White,
                    )
                }
            }
        }
    }
}
