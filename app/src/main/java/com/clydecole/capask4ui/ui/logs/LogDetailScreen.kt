package com.clydecole.capask4ui.ui.logs

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import com.clydecole.capask4ui.R
import com.clydecole.capask4ui.config.KeyAction
import com.clydecole.capask4ui.history.AskRecord
import com.clydecole.capask4ui.ui.CardDivider
import com.clydecole.capask4ui.ui.LocalCapAskColors
import com.clydecole.capask4ui.ui.PillButton
import com.clydecole.capask4ui.ui.ScaledDensity
import com.clydecole.capask4ui.ui.labelRes
import com.clydecole.capask4ui.ui.noRippleClickable
import java.io.File
import kotlin.math.absoluteValue
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val CardPeek = 26.dp
private val CardPaddingStart = 24.dp
private val CardPaddingEnd = 30.dp
private val CardPaddingTop = 50.dp
private val CardPaddingBottom = 70.dp

/**
 * Log detail popup. The slider structure comes from the reference sample:
 * - `HorizontalPager` with asymmetric content padding so the current card sits left/center;
 * - subsequent cards stay behind it with a 26dp peek and a slight scale/alpha falloff;
 * - `pageOffset` decides zIndex, translation, scale and opacity;
 * - tapping a peeking card scrolls it to the front.
 *
 * The sample's poster gradients, title/copy and page dots are deliberately not copied; the
 * card body is our own log detail.
 */
@Composable
internal fun LogDetailDialog(
    records: List<AskRecord>,
    initialId: Long?,
    onDismiss: () -> Unit,
) {
    if (records.isEmpty()) return

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        ScaledDensity {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .systemBarsPadding(),
            ) {
                LogStackPager(
                    modifier = Modifier.fillMaxSize(),
                    records = records,
                    initialId = initialId,
                )

                // Tapping the margin around the top card dismisses the dialog. The top card is
                // always the one at the pager's current position; translated-away cards do not
                // count. The strips sit above the pager but never overlap the card itself.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(CardPaddingTop)
                        .align(Alignment.TopCenter)
                        .noRippleClickable(onClick = onDismiss),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(CardPaddingBottom)
                        .align(Alignment.BottomCenter)
                        .noRippleClickable(onClick = onDismiss),
                )
                Box(
                    modifier = Modifier
                        .width(CardPaddingStart)
                        .fillMaxHeight()
                        .align(Alignment.CenterStart)
                        .noRippleClickable(onClick = onDismiss),
                )
                Box(
                    modifier = Modifier
                        .width(CardPaddingEnd)
                        .fillMaxHeight()
                        .align(Alignment.CenterEnd)
                        .noRippleClickable(onClick = onDismiss),
                )
            }
        }
    }
}

@Composable
private fun LogStackPager(
    modifier: Modifier,
    records: List<AskRecord>,
    initialId: Long?,
) {
    val initialIndex = records.indexOfFirst { it.id == initialId }.let { if (it >= 0) it else 0 }
    val pagerState = rememberPagerState(initialPage = initialIndex) { records.size }
    val coroutineScope = rememberCoroutineScope()

    HorizontalPager(
        state = pagerState,
        contentPadding = PaddingValues(
            start = CardPaddingStart,
            end = CardPaddingEnd,
            top = CardPaddingTop,
            bottom = CardPaddingBottom,
        ),
        pageSpacing = 0.dp,
        beyondViewportPageCount = 3,
        modifier = modifier,
    ) { page ->
        val pageOffset =
            (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
        val record = records[page]
        val isTopCard = pageOffset >= 0f

        Card(
            shape = RoundedCornerShape(22.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            colors = CardDefaults.cardColors(containerColor = LocalCapAskColors.current.panel),
            modifier = Modifier
                .fillMaxSize()
                .zIndex(10f + pageOffset.coerceAtMost(0f))
                .graphicsLayer {
                    shape = RoundedCornerShape(22.dp)
                    clip = false
                    shadowElevation = if (isTopCard) 12.dp.toPx() else 0f
                    if (pageOffset >= 0f) {
                        val progress = pageOffset.coerceIn(0f, 1f)
                        val scale = lerp(1f, 0.88f, progress)
                        scaleX = scale
                        scaleY = scale
                        alpha = lerp(1f, 0f, progress)
                    } else {
                        val absOffset = pageOffset.absoluteValue
                        if (absOffset > 2.3f) {
                            alpha = 0f
                        } else {
                            val peekOffsetPx = CardPeek.toPx()
                            translationX =
                                (pageOffset * size.width) + (absOffset * peekOffsetPx)
                            val scale = (1f - absOffset * 0.08f).coerceAtLeast(0.8f)
                            scaleX = scale
                            scaleY = scale
                            alpha = (1f - absOffset * 0.25f).coerceIn(0.3f, 1f)
                        }
                    }
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) {
                    if (page != pagerState.currentPage) {
                        coroutineScope.launch {
                            pagerState.animateScrollToPage(page)
                        }
                    }
                },
        ) {
            LogCardContent(record = record, index = page, total = records.size)
        }
    }
}

@Composable
private fun LogCardContent(record: AskRecord, index: Int, total: Int) {
    val colors = LocalCapAskColors.current
    val jpeg by produceState<ByteArray?>(
        initialValue = record.imageJpeg,
        key1 = record.id,
        key2 = record.imagePath,
    ) {
        value = record.imageJpeg ?: record.imagePath?.let { path ->
            withContext(Dispatchers.IO) {
                runCatching { File(path).readBytes() }.getOrNull()
            }
        }
    }
    var fullImage by remember(record.id) { mutableStateOf<ByteArray?>(null) }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 36.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = formatDateTime(record.createdAt),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(record.mode.labelRes()),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (record.isSuccess) {
                        stringResource(R.string.logs_filter_success)
                    } else {
                        stringResource(R.string.logs_filter_failure)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (record.isSuccess) colors.success else colors.danger,
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.logs_ai_input),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = colors.muted,
            )
            Spacer(modifier = Modifier.height(6.dp))
            val input = record.inputText
            val image = jpeg
            when {
                image != null -> ScreenshotPreview(
                    record = record,
                    jpeg = image,
                    onOpenImage = { fullImage = image },
                )
                record.mode == KeyAction.SCREENSHOT ->
                    ContentBox(
                        text = stringResource(R.string.logs_original_screenshot_missing),
                        error = true,
                    )
                input.isNullOrBlank() -> ContentBox(
                    text = stringResource(R.string.logs_no_text),
                    error = true,
                )
                else -> ContentBox(text = input)
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.logs_ai_reply),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = colors.muted,
            )
            Spacer(modifier = Modifier.height(6.dp))
            val answer = record.answer
            if (answer != null) {
                ContentBox(text = answer)
            } else {
                ContentBox(
                    text = record.error ?: stringResource(R.string.logs_no_reply),
                    error = true,
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
            TimingRows(record)
        }

        Text(
            text = "${total - index} / $total",
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 12.dp),
            style = MaterialTheme.typography.bodySmall,
            color = colors.muted.copy(alpha = 0.45f),
        )
    }

    fullImage?.let { bytes ->
        FullImageDialog(jpeg = bytes, onDismiss = { fullImage = null })
    }
}

@Composable
private fun ScreenshotPreview(
    record: AskRecord,
    jpeg: ByteArray,
    onOpenImage: () -> Unit,
) {
    val colors = LocalCapAskColors.current
    val thumbnail by produceState<ImageBitmap?>(initialValue = null, key1 = jpeg) {
        value = withContext(Dispatchers.Default) { decodeSampled(jpeg, 360) }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(150.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black)
            .noRippleClickable(onClick = onOpenImage),
        contentAlignment = Alignment.Center,
    ) {
        val bitmap = thumbnail
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = stringResource(R.string.logs_sent_screenshot_desc),
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                text = stringResource(R.string.logs_decoding),
                style = MaterialTheme.typography.bodySmall,
                color = Color.White,
            )
        }
    }
    Spacer(modifier = Modifier.height(6.dp))
    Text(
        text = stringResource(
            R.string.logs_screenshot_info,
            record.imageWidth,
            record.imageHeight,
            formatBytes(record.imageBytes.toLong()),
        ),
        style = MaterialTheme.typography.bodySmall,
        color = colors.muted,
    )
}

@Composable
private fun ContentBox(text: String, error: Boolean = false) {
    val colors = LocalCapAskColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 150.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.background)
            .border(1.dp, colors.border, RoundedCornerShape(12.dp))
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = if (error) colors.danger else colors.onControl,
        )
    }
}

@Composable
private fun TimingRows(record: AskRecord) {
    val colors = LocalCapAskColors.current
    Column {
        TimingRow(stringResource(R.string.logs_timing_gesture), record.gestureMs)
        Spacer(modifier = Modifier.height(4.dp))
        TimingRow(
            if (record.mode == KeyAction.SCREENSHOT) {
                stringResource(R.string.logs_timing_capture_screenshot)
            } else {
                stringResource(R.string.logs_timing_capture_text)
            },
            record.captureMs,
        )
        Spacer(modifier = Modifier.height(4.dp))
        TimingRow(stringResource(R.string.logs_timing_ai), record.aiMs)
        Spacer(modifier = Modifier.height(8.dp))
        CardDivider()
        Spacer(modifier = Modifier.height(8.dp))
        TimingRow(stringResource(R.string.logs_timing_total), record.totalMs, strong = true)
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "${record.model} · ${record.host}",
            style = MaterialTheme.typography.bodySmall,
            color = colors.muted,
        )
    }
}

@Composable
private fun TimingRow(label: String, millis: Long, strong: Boolean = false) {
    val colors = LocalCapAskColors.current
    Row {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = if (strong) colors.onControl else colors.muted,
        )
        Spacer(modifier = Modifier.weight(1f))
        Text(
            text = formatDuration(millis),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (strong) FontWeight.SemiBold else FontWeight.Normal,
            color = if (strong) colors.onControl else colors.muted,
        )
    }
}

@Composable
private fun FullImageDialog(jpeg: ByteArray, onDismiss: () -> Unit) {
    val image by produceState<ImageBitmap?>(initialValue = null, key1 = jpeg) {
        value = withContext(Dispatchers.Default) { decodeFull(jpeg) }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        ScaledDensity {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .noRippleClickable(onClick = onDismiss),
            ) {
                val bitmap = image
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap,
                        contentDescription = stringResource(R.string.logs_full_screenshot_desc),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp),
                    )
                } else {
                    Text(
                        text = stringResource(R.string.logs_loading),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }
                PillButton(
                    text = stringResource(R.string.action_close),
                    onClick = onDismiss,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(16.dp),
                )
            }
        }
    }
}

private fun decodeSampled(jpeg: ByteArray, maxEdge: Int): ImageBitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    var sample = 1
    while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxEdge) {
        sample *= 2
    }
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    val bitmap = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, options) ?: return null
    return bitmap.asImageBitmap()
}

private fun decodeFull(jpeg: ByteArray): ImageBitmap? =
    BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size)?.asImageBitmap()
