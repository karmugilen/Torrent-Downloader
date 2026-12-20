package kar.torrentdownloader

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import kar.torrentdownloader.core.PeerConnection
import kotlin.math.abs

private data class MapCountry(
    val code: String,
    val name: String,
    val longitude: Float,
    val latitude: Float,
    val rings: List<List<Offset>>,
)

/** Parsed once per process; home and details share it. */
@Volatile
private var cachedCountries: List<MapCountry>? = null

// Equirectangular projection; dots indicate country label points, not GPS fixes.
private fun project(longitude: Float, latitude: Float, size: Size): Offset =
    Offset((longitude + 180f) / 360f * size.width, (90f - latitude) / 180f * size.height)

@Composable
fun PeerWorldMap(
    peers: List<PeerConnection>,
    modifier: Modifier = Modifier,
    /** Map only, with a one-line credit: for previews on home and the overview tab. */
    compact: Boolean = false,
) {
    val context = LocalContext.current
    var countries by remember { mutableStateOf(cachedCountries) }
    var loadFailed by remember { mutableStateOf(false) }
    var selectedCode by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        if (countries != null) return@LaunchedEffect
        countries = withContext(Dispatchers.IO) {
            runCatching {
                val json = context.assets.open("world-map.json").bufferedReader().use { JSONArray(it.readText()) }
                List(json.length()) { index ->
                    val country = json.getJSONObject(index)
                    val rings = country.getJSONArray("rings")
                    MapCountry(
                        country.getString("code"), country.getString("name"),
                        country.getDouble("longitude").toFloat(), country.getDouble("latitude").toFloat(),
                        List(rings.length()) { ringIndex ->
                            val ring = rings.getJSONArray(ringIndex)
                            List(ring.length()) { pointIndex ->
                                val point = ring.getJSONArray(pointIndex)
                                Offset(point.getDouble(0).toFloat(), point.getDouble(1).toFloat())
                            }
                        },
                    )
                }
            }.getOrNull()
        }
        cachedCountries = countries
        loadFailed = countries == null
    }
    val colors = MaterialTheme.colorScheme
    val counts = remember(peers) { peers.mapNotNull { it.country }.groupingBy { it }.eachCount() }
    val mapped = remember(countries, counts) { countries.orEmpty().filter { it.code in counts } }
    val locatedCount = remember(mapped, counts) { mapped.sumOf { counts[it.code] ?: 0 } }
    val unknown = peers.size - locatedCount
    val summary = remember(mapped, counts) {
        mapped.sortedByDescending { counts[it.code] }.joinToString { "${it.name}: ${counts[it.code]}" }
    }
    val currentCounts by rememberUpdatedState(counts)
    val currentMapped by rememberUpdatedState(mapped)
    val currentSelected by rememberUpdatedState(selectedCode)
    val currentColors by rememberUpdatedState(colors)
    Spacer(
        modifier.fillMaxWidth().aspectRatio(2f)
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, colors.primary.copy(alpha = 0.12f), RoundedCornerShape(12.dp)).semantics {
                contentDescription = "World map of approximate peer countries. $summary. $unknown peers with unknown location."
            }.pointerInput(Unit) {
                detectTapGestures { tap ->
                    val dimensions = Size(size.width.toFloat(), size.height.toFloat())
                    val activeMapped = currentMapped
                    val nearest = activeMapped.minByOrNull { country ->
                        (project(country.longitude, country.latitude, dimensions) - tap).getDistanceSquared()
                    }
                    selectedCode = nearest?.takeIf {
                        (project(it.longitude, it.latitude, dimensions) - tap).getDistance() < 24.dp.toPx()
                    }?.code
                }
            }.drawWithCache {
                val allCountries = countries.orEmpty()
                // Project all polygons once per (countries, size) instead of every frame.
                val mergedLand = Path()
                val countryPaths = HashMap<String, Path>(allCountries.size)
                allCountries.forEach { country ->
                    val path = Path()
                    country.rings.forEach { ring ->
                        ring.forEachIndexed { index, point ->
                            val position = project(point.x, point.y, size)
                            if (index == 0 || abs(point.x - ring[index - 1].x) > 180f) {
                                path.moveTo(position.x, position.y)
                            } else path.lineTo(position.x, position.y)
                        }
                        path.close()
                    }
                    mergedLand.addPath(path)
                    countryPaths[country.code] = path
                }
                val landStroke = Stroke(0.5.dp.toPx())
                val ringStroke = Stroke(0.75.dp.toPx())
                val selectStroke = Stroke(1.dp.toPx())
                val bgBrush = Brush.radialGradient(
                    listOf(currentColors.primary.copy(alpha = 0.05f), currentColors.surface),
                    center = Offset(size.width / 2, size.height / 2),
                    radius = size.width.coerceAtLeast(1f),
                )
                val gridLonXs = (-120..120 step 60).map { project(it.toFloat(), 0f, size).x }
                val gridLatYs = (-60..60 step 30).map { project(0f, it.toFloat(), size).y }
                onDrawBehind {
                    val c = currentColors
                    val activeCounts = currentCounts
                    val activeMapped = currentMapped
                    val activeSelected = currentSelected
                    drawRect(bgBrush)
                    val gridColor = c.outlineVariant.copy(alpha = 0.35f)
                    gridLonXs.forEach { x -> drawLine(gridColor, Offset(x, 0f), Offset(x, size.height)) }
                    gridLatYs.forEach { y -> drawLine(gridColor, Offset(0f, y), Offset(size.width, y)) }
                    drawPath(mergedLand, c.surfaceVariant)
                    drawPath(mergedLand, c.primary.copy(alpha = 0.12f), style = landStroke)
                    activeMapped.forEach { country ->
                        val path = countryPaths[country.code] ?: return@forEach
                        drawPath(path, c.primary.copy(alpha = 0.18f))
                        drawPath(path, c.primary.copy(alpha = 0.4f), style = landStroke)
                    }
                    activeMapped.forEach { country ->
                        val point = project(country.longitude, country.latitude, size)
                        val radius = (3f + (activeCounts[country.code] ?: 1).coerceAtMost(12) * 0.4f).dp.toPx()
                        drawCircle(c.primary.copy(alpha = 0.2f), radius + 4.dp.toPx(), point)
                        drawCircle(c.primary.copy(alpha = 0.6f), radius + 2.dp.toPx(), point, style = ringStroke)
                        drawCircle(c.primary, radius * 0.65f, point)
                        if (activeSelected == country.code) drawCircle(c.onSurface, radius + 3.dp.toPx(), point, style = selectStroke)
                    }
                }
            },
    )
    val selected = mapped.firstOrNull { it.code == selectedCode }
    if (!compact) Text(
        when {
            loadFailed -> "World map unavailable"
            countries == null -> "Loading world map…"
            selected != null -> "${selected.name} · ${counts[selected.code]} connected peers"
            mapped.isNotEmpty() -> "${mapped.size} countries · $locatedCount located peers · $unknown unknown"
            else -> "No peer locations available"
        },
        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
        maxLines = 1, overflow = TextOverflow.Ellipsis,
    )
    if (!compact) Text("Country estimates · tap a marker", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
    Text(
        if (compact) "IP Geolocation by DB-IP" else "IP Geolocation by DB-IP · offline data, Oct 2026",
        modifier = Modifier.clickable { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://db-ip.com"))) },
        style = MaterialTheme.typography.labelSmall, color = colors.primary,
    )
}
