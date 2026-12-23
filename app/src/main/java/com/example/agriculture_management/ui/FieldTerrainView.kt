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
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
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
    val isValid: Boolean get() = left >= 0 && top >= 0 && right <= 1 && bottom <= 1 &&
        right - left >= .14f && bottom - top >= .14f
    fun at(u: Float, v: Float) = Offset(left + (right - left) * u, top + (bottom - top) * v)

    fun encode(): String = listOf(left, top, right, bottom).joinToString(",")

    companion object {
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

internal class SurveyLayout(bounds: SurveyBounds, project: (Offset) -> Offset) {
    val zones = List(9) { index ->
        val u = (index % 3) / 3f
        val v = (index / 3) / 3f
        val right = (index % 3 + 1) / 3f
        val bottom = (index / 3 + 1) / 3f
        TerrainZone(
            index,
            listOf(bounds.at(u, v), bounds.at(right, v), bounds.at(right, bottom), bounds.at(u, bottom))
                .map(project),
            project(bounds.at((u + right) / 2, (v + bottom) / 2))
        )
    }

    val outline = listOf(
        .035f to 0f, .96f to .035f, 1f to .18f, .975f to .91f,
        .84f to 1f, .65f to .89f, .54f to .93f, .40f to .79f,
        .24f to .90f, 0f to .84f, 0f to .14f
    ).map { (u, v) -> project(bounds.at(u, v)) }

    val dividers = (1..2).flatMap { index ->
        val at = index / 3f
        listOf(
            project(bounds.at(at, 0f)) to project(bounds.at(at, 1f)),
            project(bounds.at(0f, at)) to project(bounds.at(1f, at))
        )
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
    photoAspect: Float = 1.55f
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
    val survey = SurveyLayout(bounds, ::project)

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

internal fun terrainZoneName(index: Int): String = "${'A' + index / 3}${index % 3 + 1}"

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

private fun DrawScope.drawSurvey(layout: SurveyLayout, values: List<Double?>, selectedZone: Int = -1) {
    val outline = path(layout.outline)
    val shadow = Color(0xC2182B20)
    val line = Color(0xDFF7F9E7)
    val highlight = Color(0xFFF4FFA4)
    clipPath(outline) {
        for (zone in layout.zones) {
            val value = values.getOrNull(zone.index)?.takeIf { it in 0.0..100.0 }
            val fill = value?.let { heatColor(it).copy(alpha = .64f) } ?: Color.Transparent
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

    val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 11.sp.toPx()
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }
    val metrics = label.fontMetrics
    val padding = 5.dp.toPx()
    val height = metrics.descent - metrics.ascent + 4.dp.toPx()
    drawIntoCanvas { canvas ->
        for (zone in layout.zones) {
            val selected = zone.index == selectedZone
            val name = terrainZoneName(zone.index)
            val x = zone.anchor.x
            val y = zone.anchor.y
            val halfWidth = label.measureText(name) / 2 + padding
            label.color = if (selected) highlight.toArgb() else Color(0xE41A2E21).toArgb()
            canvas.nativeCanvas.drawRoundRect(x - halfWidth, y - height / 2, x + halfWidth, y + height / 2,
                padding, padding, label)
            label.color = if (selected) Color(0xFF182B20).toArgb() else Color.White.toArgb()
            canvas.nativeCanvas.drawText(name, x, y - (metrics.ascent + metrics.descent) / 2, label)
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
    expanded: Boolean = false
) {
    val colors = FarmColors
    val shape = RoundedCornerShape(19.dp)
    val latestZone by rememberUpdatedState(onZone)
    val bitmap = photo.bitmap
    val image = remember(bitmap) { bitmap.asImageBitmap() }
    val visibleValues = if (overlay) values else emptyList()
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var zonesOpen by remember { mutableStateOf(false) }
    val geometry = remember(canvasSize, camera.yaw, camera.pitch, camera.zoom, bounds, bitmap) {
        if (canvasSize == IntSize.Zero) null else TerrainGeometry(
            canvasSize, camera.yaw, camera.pitch, camera.zoom, bounds,
            bitmap.width.toFloat() / bitmap.height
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
                drawSurvey(scene.survey, visibleValues, selectedZone)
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
                if (values.isEmpty() || values.any { it == null }) {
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
            if (expanded) {
                IconButton(onClick = onBounds) { Icon(Icons.Outlined.CropFree, "Căn vùng khảo sát", tint = colors.accent) }
            } else {
                Box {
                    IconButton(onClick = { zonesOpen = true }) { Icon(Icons.Outlined.GridView, "Chọn khu khảo sát", tint = colors.accent) }
                    DropdownMenu(expanded = zonesOpen, onDismissRequest = { zonesOpen = false }) {
                        repeat(9) { i ->
                            DropdownMenuItem(text = { Text("Khu ${terrainZoneName(i)}") }, onClick = { onZone(i); zonesOpen = false })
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
    onDismiss: () -> Unit,
    onSave: (SurveyBounds) -> Unit
) {
    val colors = FarmColors
    var bounds by remember { mutableStateOf(initial) }
    var corner by remember { mutableStateOf<Offset?>(null) }
    val image = remember(photo.bitmap) { photo.bitmap.asImageBitmap() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Căn vùng khảo sát") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (corner == null) "Chạm góc đầu để căn cả 9 khu trên ảnh." else "Chạm góc đối diện để xem ranh giới các khu.", fontSize = 12.sp)
                Box(
                    Modifier.fillMaxWidth().aspectRatio((image.width.toFloat() / image.height).coerceIn(.75f, 2.1f))
                        .clip(RoundedCornerShape(12.dp))
                ) {
                    Image(image, "Ảnh dùng để căn vùng khảo sát", Modifier.matchParentSize(), contentScale = ContentScale.FillBounds)
                    Canvas(Modifier.matchParentSize().pointerInput(corner) {
                        detectTapGestures { offset ->
                            val point = Offset((offset.x / size.width).coerceIn(0f, 1f), (offset.y / size.height).coerceIn(0f, 1f))
                            val first = corner
                            if (first == null) corner = point
                            else {
                                val next = SurveyBounds.between(first, point)
                                if (next.isValid) {
                                    bounds = next
                                    corner = null
                                } else corner = point
                            }
                        }
                    }) {
                        val layout = SurveyLayout(bounds) { Offset(it.x * size.width, it.y * size.height) }
                        drawSurvey(layout, emptyList())
                        corner?.let { drawCircle(colors.accent, 5.dp.toPx(), Offset(it.x * size.width, it.y * size.height)) }
                    }
                }
                TextButton(onClick = { bounds = SurveyBounds.Default; corner = null }) { Text("Về vùng mặc định") }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(bounds) }, enabled = corner == null) { Text("Lưu vùng") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Hủy") } }
    )
}
