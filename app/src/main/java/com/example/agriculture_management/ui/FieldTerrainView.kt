package com.example.agriculture_management.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.agriculture_management.R
import com.example.agriculture_management.data.repository.FarmZoningPolicy
import com.example.agriculture_management.data.repository.ZoneGrid
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

internal class TerrainCamera(yaw: Float = -.27f, pitch: Float = .91f, zoom: Float = 1f) {
    var yaw by mutableFloatStateOf(yaw)
        private set
    var pitch by mutableFloatStateOf(pitch)
        private set
    var zoom by mutableFloatStateOf(zoom)
        private set

    fun orbit(horizontal: Float, vertical: Float = 0f) {
        yaw = (yaw + horizontal) % (2 * PI).toFloat()
        pitch = (pitch + vertical).coerceIn(.40f, 1.35f)
    }

    fun scale(factor: Float) {
        zoom = (zoom * factor).coerceIn(.77f, 2.35f)
    }

    fun reset() {
        yaw = -.27f
        pitch = .91f
        zoom = 1f
    }

    companion object {
        val Saver = listSaver<TerrainCamera, Float>(
            save = { listOf(it.yaw, it.pitch, it.zoom) },
            restore = { TerrainCamera(it[0], it[1], it[2]) }
        )
    }
}

@Composable
internal fun rememberTerrainCamera(plotId: String): TerrainCamera =
    rememberSaveable(plotId, saver = TerrainCamera.Saver) { TerrainCamera() }

internal data class SurveyBounds(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    val isValid: Boolean get() = left >= 0 && top >= 0 && right <= 1 && bottom <= 1 &&
        width >= MIN_SPAN && height >= MIN_SPAN
    fun at(u: Float, v: Float) = Offset(left + width * u, top + height * v)

    fun resized(newWidth: Float, newHeight: Float): SurveyBounds {
        val w = newWidth.coerceIn(MIN_SPAN, 1f)
        val h = newHeight.coerceIn(MIN_SPAN, 1f)
        val cx = (left + right) / 2f
        val cy = (top + bottom) / 2f
        val nextLeft = (cx - w / 2f).coerceIn(0f, 1f - w)
        val nextTop = (cy - h / 2f).coerceIn(0f, 1f - h)
        return SurveyBounds(nextLeft, nextTop, nextLeft + w, nextTop + h)
    }

    fun moved(dx: Float, dy: Float): SurveyBounds {
        val w = width.coerceIn(MIN_SPAN, 1f)
        val h = height.coerceIn(MIN_SPAN, 1f)
        val nextLeft = (left + dx).coerceIn(0f, 1f - w)
        val nextTop = (top + dy).coerceIn(0f, 1f - h)
        return SurveyBounds(nextLeft, nextTop, nextLeft + w, nextTop + h)
    }

    fun dragCorner(cornerIndex: Int, to: Offset): SurveyBounds {
        val x = to.x.coerceIn(0f, 1f)
        val y = to.y.coerceIn(0f, 1f)
        return when (cornerIndex) {
            0 -> SurveyBounds(minOf(x, right - MIN_SPAN), minOf(y, bottom - MIN_SPAN), right, bottom)
            1 -> SurveyBounds(left, minOf(y, bottom - MIN_SPAN), maxOf(x, left + MIN_SPAN), bottom)
            2 -> SurveyBounds(left, top, maxOf(x, left + MIN_SPAN), maxOf(y, top + MIN_SPAN))
            3 -> SurveyBounds(minOf(x, right - MIN_SPAN), top, right, maxOf(y, top + MIN_SPAN))
            else -> this
        }
    }

    fun encode(): String = listOf(left, top, right, bottom).joinToString(",")

    companion object {
        const val MIN_SPAN = 0.14f
        val Default = SurveyBounds(.18f, .22f, .83f, .77f)

        fun decode(raw: String?): SurveyBounds {
            val values = raw?.split(',')?.mapNotNull { it.toFloatOrNull() } ?: return Default
            return if (values.size == 4) SurveyBounds(values[0], values[1], values[2], values[3])
                .takeIf { it.isValid } ?: Default else Default
        }

        fun between(a: Offset, b: Offset) = SurveyBounds(
            minOf(a.x, b.x), minOf(a.y, b.y), maxOf(a.x, b.x), maxOf(a.y, b.y)
        )
    }
}

internal data class TerrainZone(val index: Int, val face: List<Offset>, val anchor: Offset)

internal class SurveyLayout(bounds: SurveyBounds, rows: Int = 3, cols: Int = rows, project: (Offset) -> Offset) {
    val rows: Int = rows.coerceIn(2, 6)
    val cols: Int = cols.coerceIn(2, 6)
    val zoneCount: Int = this.rows * this.cols
    val zones = List(zoneCount) { index ->
        val col = index % this.cols
        val row = index / this.cols
        val u = col / this.cols.toFloat()
        val v = row / this.rows.toFloat()
        val right = (col + 1) / this.cols.toFloat()
        val bottom = (row + 1) / this.rows.toFloat()
        TerrainZone(
            index,
            listOf(bounds.at(u, v), bounds.at(right, v), bounds.at(right, bottom), bounds.at(u, bottom))
                .map(project),
            project(bounds.at((u + right) / 2, (v + bottom) / 2))
        )
    }

    val outline = (if (this.rows == 3 && this.cols == 3) {
        listOf(
            .035f to 0f, .96f to .035f, 1f to .18f, .975f to .91f,
            .84f to 1f, .65f to .89f, .54f to .93f, .40f to .79f,
            .24f to .90f, 0f to .84f, 0f to .14f
        )
    } else {
        listOf(0f to 0f, 1f to 0f, 1f to 1f, 0f to 1f)
    }).map { (u, v) -> project(bounds.at(u, v)) }

    val dividers = (1 until this.cols).map { col ->
        val at = col / this.cols.toFloat()
        project(bounds.at(at, 0f)) to project(bounds.at(at, 1f))
    } + (1 until this.rows).map { row ->
        val at = row / this.rows.toFloat()
        project(bounds.at(0f, at)) to project(bounds.at(1f, at))
    }

    fun hit(position: Offset): Int? {
        if (!pointInPolygon(position, outline)) return null
        return zones.firstOrNull { pointInPolygon(position, it.face) }?.index
    }
}

internal class TerrainGeometry(
    canvas: IntSize,
    yaw: Float,
    pitch: Float,
    zoom: Float,
    bounds: SurveyBounds = SurveyBounds.Default,
    photoAspect: Float = 1.55f,
    gridRows: Int = 3,
    gridCols: Int = gridRows
) {
    private val center = Offset(canvas.width * .50f, canvas.height * .49f)
    private val width = 2.80f
    private val height = width / photoAspect.coerceIn(.75f, 2.1f)
    private val planeScale = minOf(canvas.width / 2.11f, canvas.height / 1.19f) * zoom
    private val yc = cos(yaw)
    private val ys = sin(yaw)
    private val pc = cos(pitch)
    private val ps = sin(pitch)

    val photo = quad(0f, 0f, 1f, 1f)
    val survey = SurveyLayout(bounds, gridRows, gridCols, ::project)

    private fun project(uv: Offset): Offset {
        val x = (uv.x - .5f) * width
        val z = (uv.y - .5f) * height
        val viewX = x * yc - z * ys
        val depth = x * ys + z * yc
        val perspective = 4.4f / (4.4f - depth * pc)
        return center + Offset(viewX, depth * ps) * (planeScale * perspective)
    }

    private fun quad(x0: Float, y0: Float, x1: Float, y1: Float): List<Offset> =
        listOf(Offset(x0, y0), Offset(x1, y0), Offset(x1, y1), Offset(x0, y1)).map(::project)
}

private fun pointInPolygon(point: Offset, vertices: List<Offset>): Boolean {
    var inside = false
    for (i in vertices.indices) {
        val a = vertices[i]
        val b = vertices[(i + 1) % vertices.size]
        if ((a.y > point.y) != (b.y > point.y) &&
            point.x < (b.x - a.x) * (point.y - a.y) / (b.y - a.y) + a.x
        ) inside = !inside
    }
    return inside
}

internal fun terrainZoneName(index: Int, cols: Int = 3): String {
    val c = cols.coerceIn(2, 6)
    return "${'A' + index / c}${index % c + 1}"
}

private fun path(vertices: List<Offset>): Path = Path().apply {
    moveTo(vertices.first().x, vertices.first().y)
    vertices.drop(1).forEach { lineTo(it.x, it.y) }
    close()
}

private val heatRamp = listOf(
    Color(0xFFDD2531), Color(0xFFFF7923), Color(0xFFFDED45),
    Color(0xFF75D445), Color(0xFF008354)
)

private fun heatColor(value: Double): Color {
    val index = (value / 25).toInt().coerceAtMost(3)
    return lerp(heatRamp[index], heatRamp[index + 1], ((value - index * 25) / 25).toFloat().coerceIn(0f, 1f))
}

private fun DrawScope.drawSurvey(
    layout: SurveyLayout,
    values: List<Double?>,
    selectedZone: Int = -1,
    cropColors: List<Color?> = emptyList(),
    cropLabels: List<String?> = emptyList()
) {
    val outline = path(layout.outline)
    val shadow = Color(0xC2182B20)
    val line = Color(0xDFF7F9E7)
    val highlight = Color(0xFFF4FFA4)
    clipPath(outline) {
        for (zone in layout.zones) {
            val value = values.getOrNull(zone.index)?.takeIf { it in 0.0..100.0 }
            val fill = value?.let { heatColor(it).copy(alpha = .64f) }
                ?: cropColors.getOrNull(zone.index)?.copy(alpha = .58f)
                ?: Color.Transparent
            drawPath(path(zone.face), fill)
        }
        for ((start, end) in layout.dividers) {
            drawLine(shadow, start, end, 3.dp.toPx())
            drawLine(line, start, end, 1.25.dp.toPx())
        }
        layout.zones.getOrNull(selectedZone)?.let { zone ->
            val face = path(zone.face)
            drawPath(face, shadow, style = Stroke(5.dp.toPx()))
            drawPath(face, highlight, style = Stroke(3.dp.toPx()))
        }
    }
    drawPath(outline, shadow, style = Stroke(4.dp.toPx()))
    drawPath(outline, line, style = Stroke(1.65.dp.toPx()))
    layout.zones.getOrNull(selectedZone)?.let {
        // Outline the selected edges along the footprint too, including clipped corner zones.
        clipPath(path(it.face)) {
            drawPath(outline, highlight, style = Stroke(3.dp.toPx()))
        }
    }

    val maxDim = maxOf(layout.rows, layout.cols)
    val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = when {
            maxDim >= 6 -> 7.5.sp.toPx()
            maxDim == 5 -> 8.5.sp.toPx()
            maxDim == 4 -> 9.5.sp.toPx()
            else -> 11.sp.toPx()
        }
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }
    val metrics = label.fontMetrics
    val padding = if (maxDim >= 5) 3.dp.toPx() else 5.dp.toPx()
    val height = metrics.descent - metrics.ascent + if (maxDim >= 5) 2.5.dp.toPx() else 4.dp.toPx()
    val cropTextSize = label.textSize * 0.86f
    val cropPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = cropTextSize
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }
    val cropMetrics = cropPaint.fontMetrics
    val cropGap = 2.dp.toPx()
    val cropHeight = cropMetrics.descent - cropMetrics.ascent + if (maxDim >= 5) 2.5.dp.toPx() else 4.dp.toPx()
    drawIntoCanvas { canvas ->
        for (zone in layout.zones) {
            val selected = zone.index == selectedZone
            val name = terrainZoneName(zone.index, layout.cols)
            val cropText = cropLabels.getOrNull(zone.index)?.takeIf { it.isNotBlank() }?.let { label -> if (label.length > 14) label.take(13) + "…" else label }
            val x = zone.anchor.x
            val shift = if (cropText != null) (cropHeight + cropGap) / 2 else 0f
            val y = zone.anchor.y - shift
            val halfWidth = label.measureText(name) / 2 + padding
            label.color = if (selected) highlight.toArgb() else Color(0xE41A2E21).toArgb()
            canvas.nativeCanvas.drawRoundRect(x - halfWidth, y - height / 2, x + halfWidth, y + height / 2,
                padding, padding, label)
            label.color = if (selected) Color(0xFF182B20).toArgb() else Color.White.toArgb()
            canvas.nativeCanvas.drawText(name, x, y - (metrics.ascent + metrics.descent) / 2, label)
            if (cropText != null) {
                val cropY = y + height / 2 + cropGap + cropHeight / 2
                val cropHalf = cropPaint.measureText(cropText) / 2 + padding * 0.8f
                cropPaint.color = Color(0xD90E1F15).toArgb()
                canvas.nativeCanvas.drawRoundRect(x - cropHalf, cropY - cropHeight / 2, x + cropHalf, cropY + cropHeight / 2,
                    padding * 0.8f, padding * 0.8f, cropPaint)
                cropPaint.color = Color.White.toArgb()
                canvas.nativeCanvas.drawText(cropText, x, cropY - (cropMetrics.ascent + cropMetrics.descent) / 2, cropPaint)
            }
        }
    }
}

private fun android.graphics.Canvas.projectBitmap(bitmap: Bitmap, quad: List<Offset>) {
    val width = bitmap.width.toFloat()
    val height = bitmap.height.toFloat()
    val source = floatArrayOf(0f, 0f, width, 0f, width, height, 0f, height)
    val target = quad.flatMap { listOf(it.x, it.y) }.toFloatArray()
    val matrix = Matrix()
    if (matrix.setPolyToPoly(source, 0, target, 0, 4)) {
        drawBitmap(bitmap, matrix, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    }
}

internal data class AerialPhoto(val bitmap: Bitmap, val sample: Boolean)

@Composable
internal fun rememberAerialPhoto(uri: String): AerialPhoto {
    val context = LocalContext.current
    val fallback = remember(context) {
        AerialPhoto(requireNotNull(BitmapFactory.decodeResource(context.resources, R.drawable.sample_aerial_field)), sample = true)
    }
    return key(uri) {
        val decoded by produceState<AerialPhoto>(fallback, uri, context) {
            if (uri.isBlank()) return@produceState
            val photo = withContext(Dispatchers.IO) {
                runCatching {
                    val source = if (uri.startsWith("/")) Uri.fromFile(File(uri)) else Uri.parse(uri)
                    val dimensions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    context.contentResolver.openInputStream(source)?.use { BitmapFactory.decodeStream(it, null, dimensions) }
                    val longest = maxOf(dimensions.outWidth, dimensions.outHeight)
                    val options = BitmapFactory.Options().apply {
                        inSampleSize = Integer.highestOneBit((longest / 1600).coerceAtLeast(1))
                    }
                    context.contentResolver.openInputStream(source)?.use { BitmapFactory.decodeStream(it, null, options) }
                }.getOrNull()
            }
            if (photo != null) value = AerialPhoto(photo, sample = false)
        }
        decoded
    }
}

@Composable
internal fun FieldTerrainView(
    camera: TerrainCamera,
    photo: AerialPhoto,
    bounds: SurveyBounds,
    values: List<Double?>,
    overlay: Boolean,
    selectedZone: Int,
    modifier: Modifier,
    onZone: (Int) -> Unit,
    onExpand: () -> Unit,
    onToggle: () -> Unit,
    onBounds: () -> Unit,
    layerTitle: String,
    expanded: Boolean = false,
    gridRows: Int = 3,
    gridCols: Int = gridRows,
    onGridSizeChange: ((Int, Int) -> Unit)? = null,
    cropColors: List<Color?> = emptyList(),
    cropLabels: List<String?> = emptyList(),
    cropLegend: List<Pair<String, Color>> = emptyList()
) {
    val colors = FarmColors
    val shape = RoundedCornerShape(19.dp)
    val latestZone by rememberUpdatedState(onZone)
    val bitmap = photo.bitmap
    val image = remember(bitmap) { bitmap.asImageBitmap() }
    val visibleValues = if (overlay) values else emptyList()
    val visibleCropColors = if (overlay) cropColors else emptyList()
    val visibleCropLabels = if (overlay) cropLabels else emptyList()
    val visibleLegend = if (overlay) cropLegend else emptyList()
    val safeRows = gridRows.coerceIn(2, 6)
    val safeCols = gridCols.coerceIn(2, 6)
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var zonesOpen by remember { mutableStateOf(false) }
    val geometry = remember(canvasSize, camera.yaw, camera.pitch, camera.zoom, bounds, bitmap, safeRows, safeCols) {
        if (canvasSize == IntSize.Zero) null else TerrainGeometry(
            canvasSize, camera.yaw, camera.pitch, camera.zoom, bounds,
            bitmap.width.toFloat() / bitmap.height,
            safeRows,
            safeCols
        )
    }
    Column(modifier.clip(shape).background(colors.surface).border(1.dp, colors.border, shape)) {
        val touchOrbit = if (expanded) Modifier.pointerInput(camera) {
            detectTransformGestures { _, pan, zoom, rotation ->
                camera.orbit(pan.x / size.width * 2.35f + rotation * PI.toFloat() / 180f, pan.y / size.height)
                camera.scale(zoom)
            }
        } else Modifier
        Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(topStart = 19.dp, topEnd = 19.dp)).then(touchOrbit)) {
            // A darkened copy fills gaps outside the textured plane at wide orbit angles.
            Image(image, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop, alpha = .23f)
            Canvas(Modifier.matchParentSize().onSizeChanged { canvasSize = it }
                .semantics { contentDescription = "Ảnh thửa đất góc nhìn 3D" }
                .pointerInput(geometry) {
                    detectTapGestures { point -> geometry?.survey?.hit(point)?.let(latestZone) }
                }) {
                val scene = geometry ?: return@Canvas
                drawIntoCanvas { canvas ->
                    canvas.nativeCanvas.projectBitmap(bitmap, scene.photo)
                }
                drawSurvey(scene.survey, visibleValues, selectedZone, visibleCropColors, visibleCropLabels)
            }
            val uriHandler = LocalUriHandler.current
            Text(
                if (photo.sample) "Ảnh mẫu · DP Singh Bhullar" else "Ảnh thửa đã tải lên",
                Modifier.align(Alignment.TopStart).padding(8.dp).clip(CircleShape)
                    .background(Color(0xBF102619))
                    .then(if (photo.sample) Modifier.clickable {
                        uriHandler.openUri("https://commons.wikimedia.org/wiki/File:Aerial_view_of_agricultural_fields_in_Punjab,_India.jpg")
                    } else Modifier).padding(horizontal = 9.dp, vertical = 5.dp),
                color = Color.White, fontSize = 9.sp
            )
            if (expanded && overlay) {
                val samples = values.filterNotNull()
                if (samples.isNotEmpty()) {
                    Column(
                        Modifier.align(Alignment.TopEnd).padding(8.dp)
                            .farmGlass(colors, RoundedCornerShape(12.dp), colors.surface.copy(alpha = .90f))
                            .padding(horizontal = 9.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.End
                    ) {
                        Text(layerTitle, color = colors.muted, fontSize = 9.sp)
                        Text(
                            String.format(java.util.Locale.forLanguageTag("vi-VN"), "%.1f%%", samples.average()),
                            color = colors.accent, fontSize = 18.sp, fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            if (overlay) Column(
                Modifier.align(Alignment.BottomEnd).padding(8.dp).clip(RoundedCornerShape(10.dp))
                    .background(Color(0xD511271A)).padding(horizontal = 9.dp, vertical = 5.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(layerTitle, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                if (values.any { it != null }) {
                    Box(Modifier.size(82.dp, 4.dp).clip(CircleShape).background(Brush.horizontalGradient(heatRamp)))
                    Row(Modifier.width(82.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("0%", fontSize = 8.sp, color = Color.White)
                        Text("100%", fontSize = 8.sp, color = Color.White)
                    }
                }
                if (visibleLegend.isNotEmpty()) {
                    visibleLegend.take(6).forEach { (name, color) ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(color))
                            Text(name, fontSize = 8.sp, color = Color.White, maxLines = 1)
                        }
                    }
                    if (visibleLegend.size > 6) Text("+${visibleLegend.size - 6} loại khác", fontSize = 8.sp, color = Color.White)
                    if (visibleCropColors.isNotEmpty() && visibleCropColors.any { it == null }) {
                        Text("Không màu · Chưa gán", fontSize = 8.sp, color = Color.White)
                    }
                } else if (values.isEmpty() || values.any { it == null }) {
                    Text("Không màu · Chưa đo", fontSize = 8.sp, color = Color.White)
                }
            }
            if (expanded) Column(Modifier.align(Alignment.CenterEnd).padding(5.dp)
                .clip(CircleShape).background(Color(0xB5102518))) {
                IconButton(onClick = { camera.scale(1.18f) }) { Icon(Icons.Outlined.Add, "Phóng to ảnh", tint = Color.White) }
                IconButton(onClick = { camera.scale(1 / 1.18f) }) { Icon(Icons.Outlined.Remove, "Thu nhỏ ảnh", tint = Color.White) }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onExpand) {
                Icon(if (expanded) Icons.Outlined.FullscreenExit else Icons.Outlined.Fullscreen,
                    if (expanded) "Thoát toàn màn hình" else "Mở toàn màn hình", tint = colors.accent)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Bản đồ thửa", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.text)
                Text(if (expanded) "Xoay · Nghiêng · Thu phóng" else "Ảnh trên cao · Góc nhìn 3D",
                    fontSize = 9.sp, color = colors.muted, maxLines = 1)
            }
            IconButton(onClick = onBounds) { Icon(Icons.Outlined.CropFree, "Căn vùng & thêm ô", tint = colors.accent) }
            if (!expanded) {
                Box {
                    IconButton(onClick = { zonesOpen = true }) { Icon(Icons.Outlined.GridView, "Chọn khu khảo sát", tint = colors.accent) }
                    DropdownMenu(expanded = zonesOpen, onDismissRequest = { zonesOpen = false }) {
                        if (onGridSizeChange != null) {
                            listOf(3, 4, 5).forEach { preset ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            "Lưới: ${preset}×${preset} (${preset * preset} khu)${if (safeRows == preset && safeCols == preset) " ✓" else ""}",
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    },
                                    onClick = { onGridSizeChange(preset, preset); zonesOpen = false }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Tùy chỉnh ô & vùng (${safeRows}×${safeCols})…", color = colors.accent, fontWeight = FontWeight.SemiBold) },
                                onClick = { zonesOpen = false; onBounds() }
                            )
                            HorizontalDivider()
                        }
                        repeat(safeRows * safeCols) { i ->
                            DropdownMenuItem(text = { Text("Khu ${terrainZoneName(i, safeCols)}") }, onClick = { onZone(i); zonesOpen = false })
                        }
                    }
                }
            }
            IconButton(onClick = { if (expanded) camera.reset() else camera.orbit(.34f) }) {
                Icon(if (expanded) Icons.Outlined.RestartAlt else Icons.Outlined.RotateRight,
                    if (expanded) "Đặt lại góc nhìn" else "Xoay ảnh 3D", tint = colors.accent)
            }
            IconButton(onClick = onToggle) {
                Icon(Icons.Outlined.Layers, if (overlay) "Ẩn lớp bản đồ nhiệt" else "Hiện lớp bản đồ nhiệt", tint = colors.accent)
            }
        }
    }
}

@Composable
internal fun SurveyBoundsDialog(
    photo: AerialPhoto,
    initial: SurveyBounds,
    initialRows: Int = 3,
    initialCols: Int = 3,
    plotAreaM2: Long = 0L,
    onDismiss: () -> Unit,
    onSave: (SurveyBounds, Int, Int) -> Unit
) {
    val colors = FarmColors
    fun gridProblem(nextRows: Int, nextCols: Int): String? =
        if (plotAreaM2 > 0L) FarmZoningPolicy.gridError(plotAreaM2, nextRows, nextCols) else null
    val startGrid = if (gridProblem(initialRows, initialCols) == null) {
        ZoneGrid(initialRows.coerceIn(2, 6), initialCols.coerceIn(2, 6))
    } else {
        (if (plotAreaM2 > 0L) FarmZoningPolicy.autoGrid(plotAreaM2) else null) ?: ZoneGrid(2, 2)
    }
    var bounds by remember { mutableStateOf(initial) }
    var rows by remember { mutableIntStateOf(startGrid.rows) }
    var cols by remember { mutableIntStateOf(startGrid.cols) }
    val latestBounds by rememberUpdatedState(bounds)
    val image = remember(photo.bitmap) { photo.bitmap.asImageBitmap() }

    @Composable
    fun GridStepper(
        label: String,
        value: Int,
        onChange: (Int) -> Unit,
        modifier: Modifier,
        canDecrease: Boolean = value > FarmZoningPolicy.MIN_GRID_SIDE,
        canIncrease: Boolean = value < FarmZoningPolicy.MAX_GRID_SIDE
    ) {
        Row(
            modifier.clip(RoundedCornerShape(10.dp)).background(colors.soft).padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, fontSize = 11.sp, color = colors.muted)
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { onChange((value - 1).coerceIn(FarmZoningPolicy.MIN_GRID_SIDE, FarmZoningPolicy.MAX_GRID_SIDE)) },
                    enabled = canDecrease,
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(Icons.Outlined.Remove, "Giảm $label", Modifier.size(16.dp), tint = if (canDecrease) colors.accent else colors.muted)
                }
                Text("$value", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = colors.text)
                IconButton(
                    onClick = { onChange((value + 1).coerceIn(FarmZoningPolicy.MIN_GRID_SIDE, FarmZoningPolicy.MAX_GRID_SIDE)) },
                    enabled = canIncrease,
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(Icons.Outlined.Add, "Tăng $label", Modifier.size(16.dp), tint = if (canIncrease) colors.accent else colors.muted)
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Căn vùng & chia ô khảo sát") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Kéo 4 chấm góc để chỉnh kích thước, kéo bên trong để di chuyển khung hoặc dùng thanh trượt bên dưới.",
                    fontSize = 11.sp,
                    color = colors.muted
                )
                Box(
                    Modifier.fillMaxWidth().aspectRatio((image.width.toFloat() / image.height).coerceIn(.75f, 2.1f))
                        .clip(RoundedCornerShape(12.dp))
                ) {
                    Image(image, "Ảnh dùng để căn vùng khảo sát", Modifier.matchParentSize(), contentScale = ContentScale.FillBounds)
                    Canvas(Modifier.matchParentSize().pointerInput(Unit) {
                        var activeCorner = -1
                        var draggingMove = false
                        val grabRadius = 28.dp.toPx()
                        detectDragGestures(
                            onDragStart = { start ->
                                val b = latestBounds
                                val corners = listOf(
                                    Offset(b.left * size.width, b.top * size.height),
                                    Offset(b.right * size.width, b.top * size.height),
                                    Offset(b.right * size.width, b.bottom * size.height),
                                    Offset(b.left * size.width, b.bottom * size.height)
                                )
                                val nearest = corners.mapIndexed { idx, pt ->
                                    idx to hypot(start.x - pt.x, start.y - pt.y)
                                }.minByOrNull { it.second }
                                if (nearest != null && nearest.second <= grabRadius) {
                                    activeCorner = nearest.first
                                    draggingMove = false
                                } else if (
                                    start.x in (b.left * size.width)..(b.right * size.width) &&
                                    start.y in (b.top * size.height)..(b.bottom * size.height)
                                ) {
                                    activeCorner = -1
                                    draggingMove = true
                                } else {
                                    activeCorner = -1
                                    draggingMove = false
                                }
                            },
                            onDragEnd = { activeCorner = -1; draggingMove = false },
                            onDragCancel = { activeCorner = -1; draggingMove = false },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                val b = latestBounds
                                if (activeCorner in 0..3) {
                                    val pos = Offset(
                                        (change.position.x / size.width).coerceIn(0f, 1f),
                                        (change.position.y / size.height).coerceIn(0f, 1f)
                                    )
                                    bounds = b.dragCorner(activeCorner, pos)
                                } else if (draggingMove) {
                                    bounds = b.moved(dragAmount.x / size.width, dragAmount.y / size.height)
                                }
                            }
                        )
                    }) {
                        val layout = SurveyLayout(bounds, rows, cols) { Offset(it.x * size.width, it.y * size.height) }
                        drawSurvey(layout, emptyList())
                        val rectLeft = bounds.left * size.width
                        val rectTop = bounds.top * size.height
                        val rectW = bounds.width * size.width
                        val rectH = bounds.height * size.height
                        drawRect(
                            color = Color(0x99F4FFA4),
                            topLeft = Offset(rectLeft, rectTop),
                            size = androidx.compose.ui.geometry.Size(rectW, rectH),
                            style = Stroke(width = 1.2.dp.toPx())
                        )
                        val corners = listOf(
                            Offset(rectLeft, rectTop),
                            Offset(rectLeft + rectW, rectTop),
                            Offset(rectLeft + rectW, rectTop + rectH),
                            Offset(rectLeft, rectTop + rectH)
                        )
                        corners.forEach { corner ->
                            drawCircle(Color(0xE0182B20), 9.dp.toPx(), corner)
                            drawCircle(Color(0xFFF4FFA4), 6.dp.toPx(), corner)
                        }
                    }
                }
                Text("Số ô khảo sát: ${rows}×${cols} (${rows * cols} ô)", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = colors.text)
                val currentProblem = gridProblem(rows, cols)
                if (plotAreaM2 > 0L) {
                    Text(
                        "Mỗi khu tối thiểu ${FarmZoningPolicy.MIN_ZONE_AREA_M2} m² — thửa $plotAreaM2 m² tối đa ${FarmZoningPolicy.maxZones(plotAreaM2)} khu (≈ ${decimalText(plotAreaM2 * 100 / (rows * cols), 1)} m²/khu).",
                        fontSize = 10.sp,
                        color = if (currentProblem != null) MaterialTheme.colorScheme.error else colors.muted
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GridStepper(
                        "Hàng", rows, { rows = it }, Modifier.weight(1f),
                        canDecrease = rows > FarmZoningPolicy.MIN_GRID_SIDE,
                        canIncrease = rows < FarmZoningPolicy.MAX_GRID_SIDE && gridProblem(rows + 1, cols) == null
                    )
                    GridStepper(
                        "Cột", cols, { cols = it }, Modifier.weight(1f),
                        canDecrease = cols > FarmZoningPolicy.MIN_GRID_SIDE,
                        canIncrease = cols < FarmZoningPolicy.MAX_GRID_SIDE && gridProblem(rows, cols + 1) == null
                    )
                }
                if (currentProblem != null) {
                    Text(currentProblem, fontSize = 11.sp, color = MaterialTheme.colorScheme.error)
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Chiều rộng khung: ${(bounds.width * 100).roundToInt()}%", fontSize = 11.sp, color = colors.muted)
                    Slider(
                        value = bounds.width,
                        onValueChange = { bounds = bounds.resized(it, bounds.height) },
                        valueRange = SurveyBounds.MIN_SPAN..1f
                    )
                    Text("Chiều cao khung: ${(bounds.height * 100).roundToInt()}%", fontSize = 11.sp, color = colors.muted)
                    Slider(
                        value = bounds.height,
                        onValueChange = { bounds = bounds.resized(bounds.width, it) },
                        valueRange = SurveyBounds.MIN_SPAN..1f
                    )
                }
                TextButton(onClick = {
                    bounds = SurveyBounds.Default
                    val preferred = if (gridProblem(3, 3) == null) {
                        ZoneGrid(3, 3)
                    } else {
                        (if (plotAreaM2 > 0L) FarmZoningPolicy.autoGrid(plotAreaM2) else null) ?: ZoneGrid(2, 2)
                    }
                    rows = preferred.rows
                    cols = preferred.cols
                }) {
                    Text("Về mặc định (3×3)")
                }
            }
        },
        confirmButton = {
            TextButton(enabled = gridProblem(rows, cols) == null, onClick = { onSave(bounds, rows, cols) }) { Text("Lưu vùng") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Hủy") } }
    )
}
