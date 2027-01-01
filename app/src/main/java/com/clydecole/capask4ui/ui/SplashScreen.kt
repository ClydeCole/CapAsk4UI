package com.clydecole.capask4ui.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clydecole.capask4ui.BuildConfig
import kotlin.math.hypot

/*
 * Aurora cold-start splash, ported from the user's capask_aurora_splash_screen.html.
 * It plays once per process launch, before onboarding or the main screen, and is never
 * skippable. The progress bar fills smoothly to nearly full, holds there while the startup
 * update check finishes (or waits up to one second), then finishes and reveals the app with
 * a circular clip.
 */

private const val SplashBaseMillis = 2_180L
private const val SplashProgressStartMillis = 950L
private const val SplashConnectStatusMillis = 1_450L
private const val SplashGraceMillis = 1_000L
private const val SplashFinishMillis = 180L
private const val SplashExitMillis = 580L
private const val SplashNearFull = 0.94f

// Paths copied verbatim from res/drawable/ic_launcher.xml (the existing launcher mark).
private const val LauncherRingPath =
    "M54,28a26,26 0,1 0,0 52a26,26 0,1 0,0 -52zM54,38a16,16 0,1 1,0 32a16,16 0,1 1,0 -32z"
private const val LauncherLine1Path = "M45,50h18v4h-18z"
private const val LauncherLine2Path = "M45,58h12v4h-12z"

private val AuroraBlue = Color(0xFFEAF1FF)
private val AuroraLavender = Color(0xFFF2ECFF)
private val AuroraMint = Color(0xFFE6F7F2)
private val AuroraPeach = Color(0xFFFCEEF3)
private val AuroraBlobBlue = Color(0xFFD6E6FF)
private val AuroraBlobLavender = Color(0xFFE8DCFF)
private val AuroraBlobMint = Color(0xFFC9F1E4)
private val AuroraBlobPeach = Color(0xFFFBD9E5)
private val SplashPrimary = Color(0xFF3F5FA8)
private val SplashTitle = Color(0xFF161B2B)
private val SplashSubtitleColor = Color(0xFF5E6A85)
private val SplashStatusColor = Color(0xFF68738C)
private val SplashFooterColor = Color(0xFF5F6B84)
private val SplashFooterStrong = Color(0xFF323C52)

private val CardSpringEasing = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)
private val PulseEasing = CubicBezierEasing(0.16f, 1f, 0.30f, 1f)
private val OutEasing = CubicBezierEasing(0f, 0f, 0.58f, 1f)
private val PopEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
private val RiseEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
private val BlobEasing = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)
private val BounceEasing = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)

// Fixed English splash copy: intentionally not in strings.xml, because it is identical in
// every locale.
private const val SplashAuthor = "Clyde Cole"

private enum class SplashStatus(val text: String) {
    Initializing("Initializing service..."),
    Connecting("Get updated status..."),
    Ready("Ready"),
}

private data class SplashFrame(
    val elapsedMs: Long = 0L,
    val progress: Float = 0f,
    val status: SplashStatus = SplashStatus.Initializing,
    val exitRaw: Float = 0f,
)

private fun window(elapsedMs: Long, startMs: Long, durationMs: Long): Float =
    ((elapsedMs - startMs).toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)

private fun mix(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction

/**
 * Full-screen aurora launch animation. [onWaitClosed] is called if the one-second update
 * grace period expires without a result; after that a late result must be deferred to the
 * next launch instead of popping up mid-use.
 */
@Composable
internal fun SplashScreen(
    updateCheckDone: Boolean,
    onWaitClosed: () -> Unit,
    onExitProgress: (Float) -> Unit,
    onFinished: () -> Unit,
) {
    val latestCheckDone by rememberUpdatedState(updateCheckDone)
    val latestOnWaitClosed by rememberUpdatedState(onWaitClosed)
    val latestOnExitProgress by rememberUpdatedState(onExitProgress)
    val latestOnFinished by rememberUpdatedState(onFinished)

    var frame by remember { mutableStateOf(SplashFrame()) }

    LaunchedEffect(Unit) {
        val startNanos = withFrameNanos { it }
        var finishStartMs: Long? = null
        var exitStartMs: Long? = null
        var waitClosed = false
        var finished = false
        while (!finished) {
            val nowNanos = withFrameNanos { it }
            val elapsed = (nowNanos - startNanos) / 1_000_000L

            if (finishStartMs == null && elapsed >= SplashBaseMillis) {
                if (latestCheckDone) {
                    finishStartMs = elapsed
                } else if (elapsed >= SplashBaseMillis + SplashGraceMillis) {
                    if (!waitClosed) {
                        waitClosed = true
                        latestOnWaitClosed()
                    }
                    finishStartMs = elapsed
                }
            }

            val finishStart = finishStartMs
            val progress = when {
                finishStart != null -> {
                    val raw = window(elapsed, finishStart, SplashFinishMillis)
                    val p = PopEasing.transform(raw)
                    mix(SplashNearFull, 1f, p)
                }

                elapsed >= SplashProgressStartMillis -> {
                    val raw = window(
                        elapsed,
                        SplashProgressStartMillis,
                        SplashBaseMillis - SplashProgressStartMillis,
                    )
                    SplashNearFull * PopEasing.transform(raw)
                }

                else -> 0f
            }

            val status = when {
                finishStart != null -> SplashStatus.Ready
                elapsed >= SplashConnectStatusMillis -> SplashStatus.Connecting
                else -> SplashStatus.Initializing
            }

            if (finishStart != null && exitStartMs == null &&
                elapsed >= finishStart + SplashFinishMillis
            ) {
                exitStartMs = elapsed
            }

            var exitRaw = 0f
            val exitStart = exitStartMs
            if (exitStart != null) {
                exitRaw = window(elapsed, exitStart, SplashExitMillis)
                val alphaDone = exitRaw * SplashExitMillis >= 450f
                if (exitRaw >= 1f || alphaDone) {
                    latestOnExitProgress(1f)
                    latestOnFinished()
                    finished = true
                } else {
                    latestOnExitProgress(PopEasing.transform(exitRaw))
                }
            }

            frame = SplashFrame(
                elapsedMs = elapsed,
                progress = progress,
                status = status,
                exitRaw = exitRaw,
            )
        }
    }

    // The splash cannot be dismissed early: swallow Back and all pointer input while visible.
    BackHandler(enabled = true) { }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        event.changes.forEach { it.consume() }
                    }
                }
            }
            .graphicsLayer {
                val exitFraction = frame.exitRaw * SplashExitMillis / 550f
                val scale = 1f + 0.06f * PopEasing.transform(exitFraction.coerceIn(0f, 1f))
                scaleX = scale
                scaleY = scale
                val alphaFraction = frame.exitRaw * SplashExitMillis / 450f
                alpha = 1f - OutEasing.transform(alphaFraction.coerceIn(0f, 1f))
            }
            .drawWithContent {
                if (frame.exitRaw <= 0f) {
                    drawContent()
                } else {
                    val maxRadius = hypot(size.width.toDouble(), size.height.toDouble()).toFloat()
                    val radius = maxRadius * (1f - PopEasing.transform(frame.exitRaw))
                    val path = Path().apply {
                        addOval(
                            Rect(
                                center = Offset(size.width / 2f, size.height * 0.44f),
                                radius = radius,
                            )
                        )
                    }
                    clipPath(path) { this@drawWithContent.drawContent() }
                }
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.linearGradient(
                    0f to AuroraBlue,
                    0.38f to AuroraLavender,
                    0.74f to AuroraMint,
                    1f to AuroraPeach,
                    start = Offset.Zero,
                    end = Offset(size.width, size.height),
                )
            )
        }
        AuroraBlobs(elapsedMs = frame.elapsedMs)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 28.dp)
                .padding(top = 18.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(modifier = Modifier.height(16.dp))
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                SplashBrand(
                    elapsedMs = frame.elapsedMs,
                    progress = frame.progress,
                    status = frame.status,
                )
            }
            SplashFooter(elapsedMs = frame.elapsedMs)
        }
    }
}

@Composable
private fun AuroraBlobs(elapsedMs: Long) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        fun drawBlob(
            color: Color,
            center: Offset,
            diameterDp: androidx.compose.ui.unit.Dp,
            delaySeconds: Float,
        ) {
            val seconds = elapsedMs / 1000f
            val t = (((seconds + delaySeconds) % 16f) + 16f) % 16f
            val raw = if (t < 8f) t / 8f else 1f - (t - 8f) / 8f
            val eased = BlobEasing.transform(raw)
            val radius = diameterDp.toPx() * 0.5f * (1f + 0.10f * eased)
            val drifted = center + Offset(18.dp.toPx() * eased, -22.dp.toPx() * eased)
            drawCircle(
                brush = Brush.radialGradient(
                    0f to color.copy(alpha = 0.88f),
                    0.55f to color.copy(alpha = 0.55f),
                    1f to color.copy(alpha = 0f),
                    center = drifted,
                    radius = radius,
                ),
                radius = radius,
                center = drifted,
            )
        }

        val width = size.width
        val height = size.height
        drawBlob(
            color = AuroraBlobBlue,
            center = Offset(70.dp.toPx(), 70.dp.toPx()),
            diameterDp = 260.dp,
            delaySeconds = 0f,
        )
        drawBlob(
            color = AuroraBlobLavender,
            center = Offset(width - 45.dp.toPx(), height * 0.16f + 120.dp.toPx()),
            diameterDp = 240.dp,
            delaySeconds = -2.5f,
        )
        drawBlob(
            color = AuroraBlobMint,
            center = Offset(65.dp.toPx(), height * 0.90f - 125.dp.toPx()),
            diameterDp = 250.dp,
            delaySeconds = -1.2f,
        )
        drawBlob(
            color = AuroraBlobPeach,
            center = Offset(width - 80.dp.toPx(), height - 50.dp.toPx()),
            diameterDp = 240.dp,
            delaySeconds = -3.4f,
        )
    }
}

@Composable
private fun SplashBrand(
    elapsedMs: Long,
    progress: Float,
    status: SplashStatus,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        SplashLogoStage(elapsedMs = elapsedMs)
        Spacer(modifier = Modifier.height(26.dp))
        SplashWordmark(elapsedMs = elapsedMs)
        Spacer(modifier = Modifier.height(10.dp))
        SplashSubtitle(elapsedMs = elapsedMs)
        Spacer(modifier = Modifier.height(32.dp))
        SplashLoader(
            elapsedMs = elapsedMs,
            progress = progress,
            status = status,
        )
    }
}

@Composable
private fun SplashLogoStage(elapsedMs: Long) {
    Box(
        modifier = Modifier.size(152.dp),
        contentAlignment = Alignment.Center,
    ) {
        RippleRing(elapsedMs = elapsedMs)
        LogoCard(elapsedMs = elapsedMs)
    }
}

/** Expanding rounded ripple behind the logo card, from capask_splash_screen_preview.html. */
@Composable
private fun RippleRing(elapsedMs: Long) {
    val raw = window(elapsedMs, 450L, 1_050L)
    if (elapsedMs < 450L || raw >= 1f) return

    val p = PulseEasing.transform(raw)
    val scale = mix(0.95f, 1.62f, p)
    val startColor = Color(63, 95, 168).copy(alpha = 0.35f)
    val midColor = Color(167, 222, 194).copy(alpha = 0.70f)
    val endColor = Color(244, 196, 196).copy(alpha = 0f)
    val baseColor = if (p < 0.55f) {
        lerp(startColor, midColor, p / 0.55f)
    } else {
        lerp(midColor, endColor, (p - 0.55f) / 0.45f)
    }
    val borderColor = baseColor.copy(alpha = baseColor.alpha * 0.75f * (1f - p))

    Box(
        modifier = Modifier
            .size(112.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .drawBehind {
                drawRoundRect(
                    color = borderColor,
                    cornerRadius = CornerRadius(32.dp.toPx(), 32.dp.toPx()),
                    style = Stroke(width = 2.5.dp.toPx()),
                )
            },
    )
}

@Composable
private fun LogoCard(elapsedMs: Long) {
    val popRaw = window(elapsedMs, 80L, 680L)
    val pop = CardSpringEasing.transform(popRaw)
    val shape = RoundedCornerShape(30.dp)

    Box(
        modifier = Modifier
            .size(112.dp)
            .graphicsLayer {
                val scale = mix(0.55f, 1f, pop)
                scaleX = scale
                scaleY = scale
                translationY = mix(14.dp.toPx(), 0f, pop)
                alpha = popRaw.coerceIn(0f, 1f)
            }
            .shadow(
                elevation = 20.dp,
                shape = shape,
                clip = false,
                ambientColor = SplashPrimary.copy(alpha = 0.42f),
                spotColor = SplashPrimary.copy(alpha = 0.28f),
            )
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(
                        Color(0xFF4B6CC1),
                        SplashPrimary,
                    )
                )
            ),
        contentAlignment = Alignment.Center,
    ) {
        SplashLogoMark(elapsedMs = elapsedMs)
    }
}

@Composable
private fun SplashLogoMark(elapsedMs: Long) {
    val ringPath = remember {
        PathParser().parsePathString(LauncherRingPath).toPath().apply {
            fillType = PathFillType.EvenOdd
        }
    }
    val line1Path = remember { PathParser().parsePathString(LauncherLine1Path).toPath() }
    val line2Path = remember { PathParser().parsePathString(LauncherLine2Path).toPath() }

    val ringRaw = window(elapsedMs, 320L, 620L)
    val ringP = RiseEasing.transform(ringRaw)
    val line1Raw = window(elapsedMs, 660L, 380L)
    val line1P = RiseEasing.transform(line1Raw)
    val line2Raw = window(elapsedMs, 800L, 380L)
    val line2P = RiseEasing.transform(line2Raw)

    Canvas(modifier = Modifier.fillMaxSize()) {
        scale(scale = size.minDimension / 108f, pivot = Offset.Zero) {
            if (elapsedMs >= 320L) {
                rotate(degrees = mix(-32f, 0f, ringP), pivot = Offset(54f, 54f)) {
                    scale(scale = mix(0.62f, 1f, ringP), pivot = Offset(54f, 54f)) {
                        drawPath(
                            path = ringPath,
                            color = Color.White.copy(alpha = ringP.coerceIn(0f, 1f)),
                        )
                    }
                }
            }
            if (elapsedMs >= 660L) {
                translate(left = -10f * (1f - line1P)) {
                    drawPath(
                        path = line1Path,
                        color = Color.White.copy(alpha = line1P.coerceIn(0f, 1f)),
                    )
                }
            }
            if (elapsedMs >= 800L) {
                translate(left = -10f * (1f - line2P)) {
                    drawPath(
                        path = line2Path,
                        color = Color.White.copy(alpha = line2P.coerceIn(0f, 1f)),
                    )
                }
            }
        }
    }
}

@Composable
private fun SplashWordmark(elapsedMs: Long) {
    val word = "CapAsk"
    Row(verticalAlignment = Alignment.CenterVertically) {
        word.forEachIndexed { index, char ->
            val delay = 820L + index * 50L
            val p = RiseEasing.transform(window(elapsedMs, delay, 380L))
            Text(
                text = char.toString(),
                modifier = Modifier.graphicsLayer {
                    alpha = p.coerceIn(0f, 1f)
                    translationY = 14.dp.toPx() * (1f - p)
                },
                color = SplashTitle,
                fontSize = 33.sp,
                lineHeight = 34.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.4).sp,
            )
        }
    }
}

@Composable
private fun SplashSubtitle(elapsedMs: Long) {
    val p = RiseEasing.transform(window(elapsedMs, 950L, 520L))
    Text(
        text = "READ SCREEN · ASK AI",
        modifier = Modifier.graphicsLayer {
            alpha = p
            translationY = 10.dp.toPx() * (1f - p)
        },
        color = SplashSubtitleColor,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.4.sp,
    )
}

@Composable
private fun SplashLoader(
    elapsedMs: Long,
    progress: Float,
    status: SplashStatus,
) {
    val wrapP = RiseEasing.transform(window(elapsedMs, 1_000L, 450L))
    Column(
        modifier = Modifier.graphicsLayer {
            alpha = wrapP
            translationY = 10.dp.toPx() * (1f - wrapP)
        },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .width(164.dp)
                .height(6.dp)
                .clip(RoundedCornerShape(50))
                .background(SplashPrimary.copy(alpha = 0.14f))
                .padding(1.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(progress.coerceIn(0f, 1f))
                    .clip(RoundedCornerShape(50))
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                Color(0xFF77CBB3),
                                SplashPrimary,
                                Color(0xFFDF9BB8),
                            )
                        )
                    ),
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Box(modifier = Modifier.width(164.dp)) {
            Row(
                modifier = Modifier.align(Alignment.CenterStart),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BouncingDots(elapsedMs = elapsedMs)
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = status.text,
                    modifier = Modifier.heightIn(min = 16.dp),
                    color = SplashStatusColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

/** Three pastel dots bouncing left of the progress bar (same keyframes as the preview). */
@Composable
private fun BouncingDots(elapsedMs: Long) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        BounceDot(color = SplashPrimary, delayMs = 0L, elapsedMs = elapsedMs)
        Spacer(modifier = Modifier.width(4.dp))
        BounceDot(color = Color(0xFF48C78E), delayMs = 160L, elapsedMs = elapsedMs)
        Spacer(modifier = Modifier.width(4.dp))
        BounceDot(color = Color(0xFFF09898), delayMs = 320L, elapsedMs = elapsedMs)
    }
}

@Composable
private fun BounceDot(color: Color, delayMs: Long, elapsedMs: Long) {
    val local = ((((elapsedMs - delayMs) % 1_100L) + 1_100L) % 1_100L).toFloat() / 1_100f
    val lift: Float
    val alpha: Float
    when {
        local < 0.4f -> {
            val p = BounceEasing.transform(local / 0.4f)
            lift = mix(0f, -4f, p)
            alpha = mix(0.45f, 1f, p)
        }

        local < 0.8f -> {
            val p = BounceEasing.transform((local - 0.4f) / 0.4f)
            lift = mix(-4f, 0f, p)
            alpha = mix(1f, 0.45f, p)
        }

        else -> {
            lift = 0f
            alpha = 0.45f
        }
    }

    Box(
        modifier = Modifier
            .size(6.dp)
            .graphicsLayer {
                translationY = lift.dp.toPx()
                this.alpha = alpha
            }
            .clip(CircleShape)
            .background(color),
    )
}

@Composable
private fun SplashFooter(elapsedMs: Long) {
    val p = RiseEasing.transform(window(elapsedMs, 1_080L, 550L))
    val raw = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · by $SplashAuthor"
    val versionText = remember(raw) {
        buildAnnotatedString {
            append(raw)
            val start = raw.indexOf(SplashAuthor)
            if (start >= 0) {
                addStyle(
                    SpanStyle(
                        color = SplashFooterStrong,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    start,
                    start + SplashAuthor.length,
                )
            }
        }
    }
    val shape = RoundedCornerShape(50)

    Box(
        modifier = Modifier
            .graphicsLayer {
                alpha = p
                translationY = 10.dp.toPx() * (1f - p)
            }
            .shadow(
                elevation = 4.dp,
                shape = shape,
                clip = false,
                ambientColor = SplashPrimary.copy(alpha = 0.14f),
                spotColor = SplashPrimary.copy(alpha = 0.14f),
            )
            .clip(shape)
            .background(Color.White.copy(alpha = 0.60f))
            .border(1.dp, Color.White.copy(alpha = 0.80f), shape)
            .padding(horizontal = 12.dp, vertical = 4.dp),
    ) {
        Text(
            text = versionText,
            color = SplashFooterColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}
