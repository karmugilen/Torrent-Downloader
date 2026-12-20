package kar.torrentdownloader

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.launch
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kar.torrentdownloader.core.PieceTelemetry

/*
 * Building blocks of the redesign, shared by home, details and the add sheet.
 */

/** What a download or file mostly is; picks the icon and tint of its tile. */
enum class FileKind(val label: String, val icon: ImageVector) {
    Video("Video", Icons.Default.Movie),
    Audio("Audio", Icons.Default.Audiotrack),
    Image("Image", Icons.Default.Image),
    Archive("Archive", Icons.Default.Archive),
    DiscImage("Disc image", Icons.Default.Album),
    App("App", Icons.Default.Android),
    Book("Book", Icons.AutoMirrored.Filled.MenuBook),
    Subtitle("Subtitle", Icons.Default.Subtitles),
    Document("Document", Icons.Default.Description),
    Folder("Folder", Icons.Default.Folder),
    Other("File", Icons.AutoMirrored.Filled.InsertDriveFile),
}

private val ARCHIVE = setOf("zip", "rar", "7z", "tar", "gz", "bz2", "xz", "zst", "tgz", "cab")
private val DISC = setOf("iso", "img", "dmg", "bin", "cue", "nrg", "vhd", "vmdk", "qcow2")
private val APP = setOf("apk", "apks", "xapk", "exe", "msi", "deb", "rpm", "appimage", "pkg", "flatpak", "snap")
private val BOOK = setOf("epub", "mobi", "azw3", "cbz", "cbr", "djvu", "fb2")
private val IMAGE = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "tiff", "heic", "svg", "avif")
private val DOC = setOf("pdf", "txt", "nfo", "doc", "docx", "md", "rtf", "odt", "xls", "xlsx", "ppt", "pptx", "csv", "json", "xml", "html")
private val SPLIT_ARCHIVE_EXT = Regex("r\\d\\d|\\d{3}")

fun fileKind(name: String): FileKind {
    val ext = name.substringAfterLast('.', "").lowercase()
    return when {
        name.isVideoName() -> FileKind.Video
        name.isAudioName() -> FileKind.Audio
        name.isSubtitleName() -> FileKind.Subtitle
        ext in IMAGE -> FileKind.Image
        ext in ARCHIVE || ext.matches(SPLIT_ARCHIVE_EXT) -> FileKind.Archive
        ext in DISC -> FileKind.DiscImage
        ext in APP -> FileKind.App
        ext in BOOK -> FileKind.Book
        ext in DOC -> FileKind.Document
        else -> FileKind.Other
    }
}

/** The kind that holds most of the selected bytes; a single file decides alone. */
fun DownloadEntry.dominantKind(): FileKind {
    if (files.isEmpty()) return FileKind.Folder
    val pool = files.filter { it.index in selected }.ifEmpty { files }
    return pool.groupBy { fileKind(it.name) }
        .filterKeys { it != FileKind.Subtitle && it != FileKind.Document || pool.size == 1 }
        .maxByOrNull { (_, list) -> list.sumOf { it.length } }?.key
        ?: fileKind(pool.first().name)
}

/** Colour of a kind: picked from the theme so every palette stays in harmony. */
@Composable
fun FileKind.tint(): Color {
    val c = MaterialTheme.colorScheme
    return when (this) {
        FileKind.Video, FileKind.Image -> c.primary
        FileKind.Audio, FileKind.Book -> c.tertiary
        FileKind.Archive, FileKind.DiscImage, FileKind.App -> c.secondary
        else -> c.onSurfaceVariant
    }
}

/** Rounded square with the kind's icon; optionally a progress ring drawn around it. */
@Composable
fun KindTile(kind: FileKind, size: Dp = 44.dp, progress: Float? = null, ringColor: Color = MaterialTheme.colorScheme.primary) {
    val tint = kind.tint()
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val animated by animateFloatAsState(progress ?: 0f, tween(300), label = "kindRing")
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        if (progress != null) {
            Spacer(
                Modifier.fillMaxSize().drawWithCache {
                    val stroke = 3.dp.toPx()
                    val r = CornerRadius(14.dp.toPx())
                    val ringPath = roundedRectPath(this@drawWithCache.size, 14.dp.toPx(), stroke / 2)
                    val measure = androidx.compose.ui.graphics.PathMeasure().apply { setPath(ringPath, false) }
                    val out = Path()
                    val trackStroke = Stroke(stroke)
                    val progressStroke = Stroke(stroke, cap = StrokeCap.Round)
                    onDrawBehind {
                        drawRoundRect(track, cornerRadius = r, style = trackStroke)
                        out.reset()
                        measure.getSegment(0f, measure.length * animated.coerceIn(0f, 1f), out, true)
                        drawPath(out, ringColor, style = progressStroke)
                    }
                },
            )
        }
        Box(
            Modifier.size(size - if (progress != null) 10.dp else 0.dp)
                .clip(RoundedCornerShape(if (progress != null) 10.dp else 14.dp))
                .background(tint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(kind.icon, contentDescription = kind.label, tint = tint, modifier = Modifier.size(size * 0.45f))
        }
    }
}

/** Clockwise from the top middle, so a progress trace starts at 12 o'clock. */
private fun roundedRectPath(size: Size, radius: Float, inset: Float): Path = Path().apply {
    val l = inset; val t = inset; val r = size.width - inset; val b = size.height - inset
    val rad = (radius - inset).coerceAtLeast(0f)
    val mid = (l + r) / 2
    moveTo(mid, t)
    lineTo(r - rad, t)
    arcTo(androidx.compose.ui.geometry.Rect(r - 2 * rad, t, r, t + 2 * rad), -90f, 90f, false)
    lineTo(r, b - rad)
    arcTo(androidx.compose.ui.geometry.Rect(r - 2 * rad, b - 2 * rad, r, b), 0f, 90f, false)
    lineTo(l + rad, b)
    arcTo(androidx.compose.ui.geometry.Rect(l, b - 2 * rad, l + 2 * rad, b), 90f, 90f, false)
    lineTo(l, t + rad)
    arcTo(androidx.compose.ui.geometry.Rect(l, t, l + 2 * rad, t + 2 * rad), 180f, 90f, false)
    lineTo(mid, t)
}

/**
 * Live speed graph: download as a filled area, upload as a thin line, both on
 * one scale. Empty history draws a flat baseline.
 */
@Composable
fun SpeedGraph(
    series: SpeedHistory.Series,
    modifier: Modifier = Modifier,
    down: Color = MaterialTheme.colorScheme.primary,
    up: Color = MaterialTheme.colorScheme.tertiary,
    showUpload: Boolean = true,
    grid: Boolean = true,
) {
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
    Spacer(
        modifier
            .semantics { contentDescription = "Speed over the last minute, peak ${formatSpeed(series.peakDown)}" }
            .drawWithCache {
                val peak = maxOf(series.peakDown, if (showUpload) series.peakUp else 0L, 1L).toFloat() * 1.15f
                val step = size.width / (SpeedHistory.SIZE - 1)
                fun points(values: List<Long>): List<Offset> {
                    val start = SpeedHistory.SIZE - values.size
                    return values.mapIndexed { i, v -> Offset((start + i) * step, size.height - v / peak * size.height) }
                }
                fun smooth(pts: List<Offset>): Path = Path().apply {
                    if (pts.isEmpty()) return@apply
                    moveTo(pts[0].x, pts[0].y)
                    for (i in 1 until pts.size) {
                        val a = pts[i - 1]; val b = pts[i]
                        val cx = (a.x + b.x) / 2
                        cubicTo(cx, a.y, cx, b.y, b.x, b.y)
                    }
                }
                val dp = points(series.down)
                val downLine = if (dp.size >= 2) smooth(dp) else null
                val downArea = if (downLine != null) Path().apply {
                    addPath(downLine)
                    lineTo(dp.last().x, size.height)
                    lineTo(dp.first().x, size.height)
                    close()
                } else null
                val downBrush = Brush.verticalGradient(listOf(down.copy(alpha = 0.35f), down.copy(alpha = 0.02f)))
                val downStroke = Stroke(2.dp.toPx(), cap = StrokeCap.Round)
                val downDotRadius = 3.dp.toPx()
                val upPts = if (showUpload && series.peakUp > 0) points(series.up) else emptyList()
                val upLine = if (upPts.size >= 2) smooth(upPts) else null
                val upStroke = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round)
                val baselineColor = down.copy(alpha = 0.4f)
                onDrawBehind {
                    if (grid) for (i in 1..3) {
                        val y = size.height * i / 4f
                        drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                    }
                    if (downLine != null && downArea != null) {
                        drawPath(downArea, downBrush)
                        drawPath(downLine, down, style = downStroke)
                        drawCircle(down, downDotRadius, dp.last())
                    } else {
                        drawLine(baselineColor, Offset(0f, size.height - 1f), Offset(size.width, size.height - 1f), strokeWidth = 2f)
                    }
                    if (upLine != null) {
                        drawPath(upLine, up, style = upStroke)
                    }
                }
            },
    )
}

/**
 * One-line map of the torrent's pieces: each slice is a bucket, filled by how
 * much of it is verified; amber where pieces are arriving right now. The same
 * colours as the full piece grid.
 */
@Composable
fun PieceStrip(map: PieceTelemetry?, modifier: Modifier = Modifier, height: Dp = 10.dp) {
    val colors = MaterialTheme.colorScheme
    val pieces = LocalPieceColors.current
    val done = pieces.done ?: colors.primary
    val track = colors.surfaceContainerHighest
    val skipped = colors.surfaceContainer
    Canvas(
        modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(height / 2))
            .semantics { contentDescription = "Piece map" },
    ) {
        drawRect(track)
        val buckets = map?.buckets.orEmpty()
        if (buckets.isEmpty()) return@Canvas
        val w = size.width / buckets.size
        buckets.forEachIndexed { i, b ->
            val x = i * w
            val color = when {
                b.selected == 0 && b.verified == 0 -> skipped
                b.receiving > 0 && b.selectedVerified < b.selected -> pieces.getting
                else -> {
                    val denom = (if (b.selected > 0) b.selected else b.total).coerceAtLeast(1)
                    val got = if (b.selected > 0) b.selectedVerified else b.verified
                    val f = got.toFloat() / denom
                    if (f <= 0f) track else lerp(track, done, 0.25f + 0.75f * f)
                }
            }
            drawRect(color, Offset(x, 0f), Size(w + 0.5f, size.height))
        }
    }
}

/** Big circular progress with the percentage inside. */
@Composable
fun ProgressRing(
    progress: Float,
    modifier: Modifier = Modifier,
    size: Dp = 112.dp,
    stroke: Dp = 10.dp,
    color: Color = MaterialTheme.colorScheme.primary,
    caption: String? = null,
) {
    val animated by animateFloatAsState(progress.coerceIn(0f, 1f), tween(400), label = "progressRing")
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val s = stroke.toPx()
            val arcSize = Size(this.size.width - s, this.size.height - s)
            val tl = Offset(s / 2, s / 2)
            drawArc(track, 0f, 360f, false, tl, arcSize, style = Stroke(s))
            drawArc(
                Brush.sweepGradient(listOf(color.copy(alpha = 0.55f), color, color.copy(alpha = 0.55f))),
                -90f, 360f * animated, false, tl, arcSize, style = Stroke(s, cap = StrokeCap.Round),
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "${(animated * 100).toInt()}%",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
                color = MaterialTheme.colorScheme.onSurface,
            )
            caption?.let {
                Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}

/** Small label over a large number; the unit of the dashboards. */
@Composable
fun Metric(label: String, value: String, modifier: Modifier = Modifier, accent: Color = MaterialTheme.colorScheme.onSurface, big: Boolean = false) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        Text(
            value,
            style = (if (big) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleSmall)
                .copy(fontWeight = FontWeight.Bold, fontFamily = FontFamily.Default, letterSpacing = (-0.3).sp),
            color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

/** A state badge: a dot and a word, tinted by meaning. */
@Composable
fun StatePill(text: String, color: Color, modifier: Modifier = Modifier) {
    Row(
        modifier.background(color.copy(alpha = 0.14f), RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(Modifier.size(6.dp).background(color, CircleShape))
        Text(text, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = color, maxLines = 1)
    }
}

/** What a download is doing, in one word, and the colour that goes with it. */
data class EntryMood(val label: String, val color: Color)

@Composable
fun DownloadEntry.mood(): EntryMood {
    val c = MaterialTheme.colorScheme
    val seeding = liveStatus()?.seeding == true && !paused
    val isPaused = paused || lifecycleState == EntryLifecycleState.PAUSED ||
        (metadataReady && (lifecycleState == EntryLifecycleState.STOPPED || engineId == null) && !complete)
    return when {
        error != null || lifecycleState == EntryLifecycleState.ERROR -> EntryMood("Error", c.error)
        isDeleting -> EntryMood("Removing", c.onSurfaceVariant)
        checking -> EntryMood("Checking $checkPercent%", c.tertiary)
        seeding -> EntryMood("Seeding", c.tertiary)
        complete -> EntryMood("Finished", c.primary)
        controlsBusy() -> EntryMood(stateLabel(), c.onSurfaceVariant)
        isPaused -> EntryMood("Paused", c.onSurfaceVariant)
        !metadataReady -> EntryMood("Fetching info", c.secondary)
        (liveDownloadSpeed() ?: 0L) > 0L -> EntryMood("Downloading", c.primary)
        else -> EntryMood("Connecting", c.secondary)
    }
}

/** 🇩🇪 from "DE"; empty for anything that is not two letters. */
fun countryFlag(code: String?): String {
    val c = code?.uppercase()?.takeIf { it.length == 2 && it.all { ch -> ch in 'A'..'Z' } } ?: return ""
    return String(Character.toChars(0x1F1E6 + (c[0] - 'A'))) + String(Character.toChars(0x1F1E6 + (c[1] - 'A')))
}

/**
 * Material 3 Expressive style wavy progress: the done part is a rounded sine
 * wave that drifts while [moving], the rest a flat rounded track with a small
 * gap. Material3 1.3 has no LinearWavyProgressIndicator, so it is drawn here.
 */
@Composable
fun WavyProgress(
    progress: Float,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    moving: Boolean = true,
    strokeWidth: Dp = 4.dp,
    wavelength: Dp = 28.dp,
) {
    val p = progress.coerceIn(0f, 1f)
    val phase = if (moving) {
        androidx.compose.animation.core.rememberInfiniteTransition(label = "wavy").animateFloat(
            initialValue = 0f, targetValue = 1f,
            animationSpec = androidx.compose.animation.core.infiniteRepeatable(
                androidx.compose.animation.core.tween(1400, easing = androidx.compose.animation.core.LinearEasing),
            ),
            label = "wavyPhase",
        )
    } else null
    val path = remember { Path() }
    Canvas(
        modifier.height(strokeWidth * 3).semantics { contentDescription = "${(p * 100).toInt()} percent" },
    ) {
        val sw = strokeWidth.toPx()
        val mid = size.height / 2
        val amp = (size.height - sw) / 2 * 0.9f
        val wl = wavelength.toPx()
        val gap = sw * 1.5f
        val end = size.width * p
        // Track: from just after the wave to the end, flat and rounded.
        val trackStart = if (p > 0f) end + gap + sw / 2 else 0f
        if (trackStart < size.width - sw / 2) {
            drawLine(trackColor, Offset(trackStart.coerceAtLeast(sw / 2), mid), Offset(size.width - sw / 2, mid), sw, StrokeCap.Round)
        }
        if (end <= sw / 2) return@Canvas
        // Flatten the wave near 0 % and 100 % so it settles in and out.
        val settle = (minOf(p, 1f - p) * 12f).coerceIn(0f, 1f)
        val shift = (phase?.value ?: 0f) * wl
        path.reset()
        val startX = sw / 2
        val stopX = end - sw / 2
        var x = startX
        val step = 3f
        path.moveTo(x, mid + amp * settle * kotlin.math.sin((x + shift) / wl * 2f * kotlin.math.PI.toFloat()))
        while (x < stopX) {
            x = minOf(x + step, stopX)
            path.lineTo(x, mid + amp * settle * kotlin.math.sin((x + shift) / wl * 2f * kotlin.math.PI.toFloat()))
        }
        drawPath(path, color, style = Stroke(sw, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
    }
}

/**
 * Crisp, non-sticky iOS-style vertical spring bounce at list ends.
 * Only activates when [canScroll] is true (pages that actually overflow the
 * viewport), translates on the GPU without stretching cards, and yields
 * immediately when you swipe in the opposite direction.
 */
@Composable
fun Modifier.verticalSpringBounce(canScroll: () -> Boolean): Modifier {
    val scope = rememberCoroutineScope()
    val offset = remember { Animatable(0f) }
    val density = LocalDensity.current
    val maxDragPx = remember(density) { with(density) { 44.dp.toPx() } }
    val maxFlingPx = remember(density) { with(density) { 24.dp.toPx() } }
    val currentCanScroll by androidx.compose.runtime.rememberUpdatedState(canScroll)
    val connection = remember(scope, offset, maxDragPx, maxFlingPx) {
        val settleSpec = spring<Float>(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        )
        val kickSpec = tween<Float>(
            durationMillis = 75,
            easing = FastOutSlowInEasing,
        )
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                val cur = offset.value
                if (cur > 0f && available.y < 0f) {
                    val next = (cur + available.y).coerceAtLeast(0f)
                    scope.launch { offset.snapTo(next) }
                    return Offset(0f, next - cur)
                }
                if (cur < 0f && available.y > 0f) {
                    val next = (cur + available.y).coerceAtMost(0f)
                    scope.launch { offset.snapTo(next) }
                    return Offset(0f, next - cur)
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (!currentCanScroll() || source != NestedScrollSource.UserInput || available.y == 0f) return Offset.Zero
                val cur = offset.value
                val progress = (kotlin.math.abs(cur) / maxDragPx).coerceIn(0f, 1f)
                val next = (cur + available.y * 0.35f * (1f - progress)).coerceIn(-maxDragPx, maxDragPx)
                scope.launch { offset.snapTo(next) }
                return Offset(0f, available.y)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                val cur = offset.value
                if (cur != 0f) {
                    val sameDirection = (cur > 0f && available.y > 0f) || (cur < 0f && available.y < 0f)
                    scope.launch { offset.animateTo(0f, settleSpec) }
                    return if (sameDirection) Velocity(0f, available.y) else Velocity.Zero
                }
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (offset.value != 0f) {
                    scope.launch { offset.animateTo(0f, settleSpec) }
                } else if (currentCanScroll() && kotlin.math.abs(available.y) > 400f) {
                    val kick = (available.y * 0.008f).coerceIn(-maxFlingPx, maxFlingPx)
                    scope.launch {
                        offset.animateTo(kick, kickSpec)
                        offset.animateTo(0f, settleSpec)
                    }
                }
                return Velocity.Zero
            }
        }
    }
    return this
        .clipToBounds()
        .nestedScroll(connection)
        .graphicsLayer { translationY = offset.value }
}
