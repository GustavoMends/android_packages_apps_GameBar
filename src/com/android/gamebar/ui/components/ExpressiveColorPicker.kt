/*
 * Copyright (C) 2026 kenway214
 * SPDX-License-Identifier: Apache-2.0
 */

@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)

package com.android.gamebar.ui.components

import android.app.WallpaperManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.android.gamebar.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

private val HueSpectrum =
    listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)

@Composable
fun ExpressiveColorPickerDialog(
    title: String,
    initialColor: Int,
    defaultColor: Int,
    showAlpha: Boolean = false,
    onDismiss: () -> Unit,
    onApply: (Int) -> Unit,
) {
    val context = LocalContext.current
    var hex by rememberSaveable { mutableStateOf(formatHex(initialColor, showAlpha)) }
    var color by rememberSaveable { mutableIntStateOf(if (showAlpha) initialColor else (initialColor or 0xff000000.toInt())) }
    var alpha by rememberSaveable { mutableFloatStateOf(if (showAlpha) AndroidColor.alpha(initialColor) / 255f else 1f) }
    var imageMode by rememberSaveable { mutableStateOf(false) }
    var imageUri by rememberSaveable { mutableStateOf<String?>(null) }
    var imageBitmap by remember(imageMode, imageUri) { mutableStateOf<Bitmap?>(null) }
    var imageColors by remember(imageMode, imageUri) { mutableStateOf<List<Int>>(emptyList()) }
    var imageLoading by remember(imageMode, imageUri) { mutableStateOf(imageMode) }
    var rgbMode by rememberSaveable { mutableStateOf(false) }

    val scroll = key(imageMode, imageUri) { rememberScrollState() }
    val keyboard = LocalSoftwareKeyboardController.current

    val originalHsv = remember(initialColor) {
        FloatArray(3).also { AndroidColor.colorToHSV(initialColor, it) }
    }
    var hsv by rememberSaveable { mutableStateOf(originalHsv.copyOf()) }

    fun buildColor(h: FloatArray, a: Float): Int {
        val rgb = AndroidColor.HSVToColor(h)
        val alphaInt = (a * 255f).roundToInt().coerceIn(0, 255)
        return (alphaInt shl 24) or (rgb and 0x00FFFFFF)
    }

    fun selectColor(value: Int, updateHex: Boolean = true) {
        val targetAlpha = if (showAlpha) AndroidColor.alpha(value) / 255f else 1f
        alpha = targetAlpha
        color = if (showAlpha) value else (value or 0xff000000.toInt())
        if (updateHex) hex = formatHex(color, showAlpha)
        hsv = FloatArray(3).also {
            AndroidColor.colorToHSV(color, it)
            if (it[1] == 0f) it[0] = hsv[0]
            if (it[2] == 0f) it[1] = hsv[1]
        }
    }

    fun changeHsv(value: FloatArray) {
        hsv = value
        color = buildColor(value, alpha)
        hex = formatHex(color, showAlpha)
    }

    fun changeAlpha(newAlpha: Float) {
        alpha = newAlpha
        val alphaByte = (newAlpha * 255f).roundToInt().coerceIn(0, 255)
        color = (color and 0x00FFFFFF) or (alphaByte shl 24)
        hex = formatHex(color, showAlpha)
    }

    fun changeRgb(r: Int, g: Int, b: Int) {
        val newColor = if (showAlpha) {
            val a = (alpha * 255f).roundToInt().coerceIn(0, 255)
            AndroidColor.argb(a, r, g, b)
        } else {
            AndroidColor.rgb(r, g, b)
        }
        selectColor(newColor)
    }

    val importImageLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null) {
                imageUri = uri.toString()
                imageMode = true
            }
        }

    fun openImage() {
        try {
            importImageLauncher.launch("image/*")
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, R.string.image_load_failed, Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(imageMode, imageUri) {
        if (!imageMode) return@LaunchedEffect

        keyboard?.hide()
        val uri = imageUri
        val (bitmap, colors) = withContext(Dispatchers.IO) {
            if (uri == null) {
                loadWallpaperBitmap(context)
            } else {
                decodeUriBitmap(context, Uri.parse(uri)) to emptyList()
            }
        }
        imageBitmap = bitmap
        imageColors = colors
        imageLoading = false
    }

    val parsed = parsePickerHex(hex, showAlpha)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .widthIn(max = 520.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(32.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
        ) {
            BoxWithConstraints(Modifier.fillMaxWidth().heightIn(max = 760.dp)) {
                // Give the editor room to scroll when the window is shortened by the IME.
                val compactHeight = maxHeight < 360.dp
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (compactHeight) Modifier.verticalScroll(scroll) else Modifier)
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = if (!imageMode) title
                               else if (imageUri == null) stringResource(R.string.pick_wallpaper)
                               else stringResource(R.string.image_palette),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.semantics { heading() },
                    )

                    Column(
                        modifier = if (compactHeight) Modifier else Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(scroll),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        PickerColorPreview(
                            original = initialColor,
                            selected = color,
                            showAlpha = showAlpha,
                        )

                        if (imageMode) {
                            if (imageLoading) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(240.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(48.dp))
                                }
                            }

                            imageBitmap?.let { bitmap ->
                                Text(
                                    text = stringResource(R.string.image_pick_hint),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                PickerImageCanvas(bitmap = bitmap, onColor = { selectColor(it) })
                            }

                            if (!imageLoading && imageBitmap == null && imageColors.isEmpty()) {
                                Text(
                                    text = stringResource(
                                        if (imageUri == null) R.string.wallpaper_image_unavailable
                                        else R.string.image_load_failed
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }

                            if (imageColors.isNotEmpty()) {
                                Text(
                                    text = stringResource(R.string.wallpaper_extracted_colors),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    imageColors.forEach { seed ->
                                        val isSelected = (color and 0x00FFFFFF) == (seed and 0x00FFFFFF)
                                        val description = stringResource(R.string.sampled_color, "#${formatHex(seed, false)}")
                                        Box(
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(CircleShape)
                                                .semantics {
                                                    contentDescription = description
                                                    selected = isSelected
                                                }
                                                .background(Color(seed or 0xFF000000.toInt()))
                                                .clickable { selectColor(seed) }
                                                .border(
                                                    width = if (isSelected) 3.dp else 1.dp,
                                                    color = if (isSelected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.4f),
                                                    shape = CircleShape,
                                                ),
                                        )
                                    }
                                }
                            }

                            FilledTonalButton(
                                onClick = { imageMode = false },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                            ) {
                                Text(stringResource(R.string.adjust_color))
                            }

                            OutlinedButton(
                                onClick = ::openImage,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                            ) {
                                Text(stringResource(R.string.pick_image))
                            }
                        } else {
                            // 2D Saturation/Brightness Field + Hue Slider
                            PickerColorField(hsv = hsv, onChange = { s, v ->
                                changeHsv(floatArrayOf(hsv[0], s, v))
                            })

                            Text(
                                text = stringResource(R.string.color_field_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )

                            PickerChannelSlider(
                                title = stringResource(R.string.hue),
                                value = hsv[0],
                                range = 0f..360f,
                                valueLabel = stringResource(R.string.degree_value, hsv[0].roundToInt()),
                                colors = HueSpectrum,
                                onChange = {
                                    changeHsv(hsv.copyOf().also { c -> c[0] = it })
                                },
                            )

                            if (showAlpha) {
                                val alphaPct = (alpha * 100f).roundToInt()
                                PickerChannelSlider(
                                    title = stringResource(R.string.alpha_channel),
                                    value = alpha * 100f,
                                    range = 0f..100f,
                                    valueLabel = stringResource(R.string.percent_value, alphaPct),
                                    colors = listOf(
                                        Color(AndroidColor.HSVToColor(hsv)).copy(alpha = 0f),
                                        Color(AndroidColor.HSVToColor(hsv)).copy(alpha = 1f)
                                    ),
                                    onChange = { changeAlpha(it / 100f) },
                                )
                            }

                            // Hex Text Field
                            OutlinedTextField(
                                value = hex,
                                onValueChange = { input ->
                                    hex = input.trim().removePrefix("#").uppercase(Locale.ROOT)
                                    parsePickerHex(hex, showAlpha)?.let { selectColor(it, updateHex = false) }
                                },
                                label = { Text(stringResource(R.string.hex_color)) },
                                prefix = { Text("#") },
                                singleLine = true,
                                isError = parsed == null,
                                supportingText = {
                                    if (parsed == null) {
                                        Text(stringResource(if (showAlpha) R.string.hex_invalid_alpha else R.string.hex_invalid))
                                    }
                                },
                                shape = RoundedCornerShape(16.dp),
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.Characters,
                                    autoCorrectEnabled = false,
                                    keyboardType = KeyboardType.Ascii,
                                    imeAction = ImeAction.Done,
                                ),
                                keyboardActions = KeyboardActions(onDone = { keyboard?.hide() }),
                                modifier = Modifier.fillMaxWidth(),
                            )

                            // Fine-tune controls (HSV / RGB)
                            PickerChannelControls(
                                hsv = hsv,
                                color = color,
                                rgbMode = rgbMode,
                                onModeChange = { rgbMode = it },
                                onHsvChange = ::changeHsv,
                                onRgbChange = ::changeRgb,
                            )

                            // Reset to original color button
                            TextButton(
                                onClick = {
                                    selectColor(initialColor)
                                    hsv = originalHsv.copyOf()
                                },
                                enabled = color != initialColor || !hsv.contentEquals(originalHsv) || parsed == null,
                                modifier = Modifier.align(Alignment.End),
                            ) {
                                Text(stringResource(R.string.reset_picker_color))
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                            // Wallpaper & Image pickers
                            FilledTonalButton(
                                onClick = {
                                    imageUri = null
                                    hex = formatHex(color, showAlpha)
                                    imageMode = true
                                },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                shape = RoundedCornerShape(16.dp),
                            ) {
                                Text(stringResource(R.string.pick_wallpaper))
                            }

                            OutlinedButton(
                                onClick = ::openImage,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                shape = RoundedCornerShape(16.dp),
                            ) {
                                Text(stringResource(R.string.pick_image))
                            }
                        }
                    }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    ) {
                        TextButton(
                            onClick = { selectColor(defaultColor) },
                            enabled = color != defaultColor || parsed == null,
                        ) {
                            Text(stringResource(R.string.default_color))
                        }
                        TextButton(onClick = onDismiss) {
                            Text(stringResource(android.R.string.cancel))
                        }
                        Button(
                            onClick = { parsed?.let(onApply) },
                            enabled = parsed != null,
                            shape = RoundedCornerShape(16.dp),
                        ) {
                            Text(stringResource(R.string.use_color))
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun PickerColorPreview(
    original: Int,
    selected: Int,
    showAlpha: Boolean,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        listOf(R.string.original_color to original, R.string.new_color to selected)
            .forEachIndexed { index, (labelRes, argb) ->
                val displayColor = Color(if (showAlpha) argb else (argb or 0xff000000.toInt()))
                val previewBackground = displayColor.compositeOver(MaterialTheme.colorScheme.surfaceContainerHigh)
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    shape = if (index == 0) {
                        RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp, topEnd = 8.dp, bottomEnd = 8.dp)
                    } else {
                        RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp, topEnd = 20.dp, bottomEnd = 20.dp)
                    },
                    color = displayColor,
                    contentColor = if (previewBackground.luminance() > 0.179f) Color.Black else Color.White,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                ) {
                    Column(
                        modifier = Modifier
                            .heightIn(min = 72.dp)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                    ) {
                        Text(
                            text = stringResource(labelRes),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = "#" + formatHex(argb, showAlpha),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
    }
}

@Composable
private fun PickerColorField(
    hsv: FloatArray,
    onChange: (Float, Float) -> Unit,
) {
    val currentOnChange by rememberUpdatedState(onChange)
    val haptic = LocalHapticFeedback.current
    var dragging by remember { mutableStateOf(false) }
    val handleRadius by animateDpAsState(
        targetValue = if (dragging) 14.dp else 10.dp,
        animationSpec = spring(),
        label = "handle radius",
    )
    val shape = RoundedCornerShape(24.dp)
    val fieldDescription = stringResource(R.string.color_field)
    val fieldValue = stringResource(
        R.string.color_field_value, (hsv[1] * 100f).roundToInt(), (hsv[2] * 100f).roundToInt()
    )

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(192.dp)
            .semantics {
                contentDescription = fieldDescription
                stateDescription = fieldValue
            }
            .clip(shape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .pointerInput(Unit) {
                fun select(point: Offset) {
                    if (size.width > 0 && size.height > 0) {
                        val inset = minOf(18.dp.toPx(), size.width / 2f, size.height / 2f)
                        val s = ((point.x - inset) / (size.width - 2f * inset).coerceAtLeast(1f)).coerceIn(0f, 1f)
                        val v = (1f - (point.y - inset) / (size.height - 2f * inset).coerceAtLeast(1f)).coerceIn(0f, 1f)
                        currentOnChange(s, v)
                    }
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    dragging = true
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    select(down.position)
                    try {
                        drag(down.id) { change ->
                            change.consume()
                            select(change.position)
                        }
                    } finally {
                        dragging = false
                    }
                }
            }
    ) {
        val hueColor = Color(AndroidColor.HSVToColor(floatArrayOf(hsv[0], 1f, 1f)))
        val inset = minOf(18.dp.toPx(), size.width / 2f, size.height / 2f)

        // Horizontal white -> Hue gradient
        drawRect(
            brush = Brush.horizontalGradient(
                listOf(Color.White, hueColor),
                startX = inset,
                endX = (size.width - inset).coerceAtLeast(inset + 1f),
            )
        )
        // Vertical transparent -> Black gradient
        drawRect(
            brush = Brush.verticalGradient(
                listOf(Color.Transparent, Color.Black),
                startY = inset,
                endY = (size.height - inset).coerceAtLeast(inset + 1f),
            )
        )

        val radius = handleRadius.toPx()
        val center = Offset(
            x = inset + hsv[1] * (size.width - 2f * inset),
            y = inset + (1f - hsv[2]) * (size.height - 2f * inset),
        )

        // Indicator
        drawCircle(Color(AndroidColor.HSVToColor(hsv)), radius, center)
        drawCircle(Color.Black, radius, center, style = Stroke(5.dp.toPx()))
        drawCircle(Color.White, radius, center, style = Stroke(2.5.dp.toPx()))
    }
}

@Composable
internal fun PickerChannelControls(
    hsv: FloatArray,
    color: Int,
    rgbMode: Boolean,
    onModeChange: (Boolean) -> Unit,
    onHsvChange: (FloatArray) -> Unit,
    onRgbChange: (Int, Int, Int) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.fine_tune_color),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )

            Row(
                modifier = Modifier.selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = !rgbMode,
                    onClick = { onModeChange(false) },
                    label = { Text(stringResource(R.string.color_mode_hsv)) },
                    shape = RoundedCornerShape(12.dp),
                )
                FilterChip(
                    selected = rgbMode,
                    onClick = { onModeChange(true) },
                    label = { Text(stringResource(R.string.color_mode_rgb)) },
                    shape = RoundedCornerShape(12.dp),
                )
            }

            if (rgbMode) {
                val r = AndroidColor.red(color)
                val g = AndroidColor.green(color)
                val b = AndroidColor.blue(color)

                PickerChannelSlider(
                    title = stringResource(R.string.red_channel),
                    value = r.toFloat(),
                    range = 0f..255f,
                    valueLabel = stringResource(R.string.tone_value, r),
                    colors = listOf(Color(AndroidColor.rgb(0, g, b)), Color(AndroidColor.rgb(255, g, b))),
                    steps = 254,
                    onChange = { onRgbChange(it.roundToInt(), g, b) },
                )
                PickerChannelSlider(
                    title = stringResource(R.string.green_channel),
                    value = g.toFloat(),
                    range = 0f..255f,
                    valueLabel = stringResource(R.string.tone_value, g),
                    colors = listOf(Color(AndroidColor.rgb(r, 0, b)), Color(AndroidColor.rgb(r, 255, b))),
                    steps = 254,
                    onChange = { onRgbChange(r, it.roundToInt(), b) },
                )
                PickerChannelSlider(
                    title = stringResource(R.string.blue_channel),
                    value = b.toFloat(),
                    range = 0f..255f,
                    valueLabel = stringResource(R.string.tone_value, b),
                    colors = listOf(Color(AndroidColor.rgb(r, g, 0)), Color(AndroidColor.rgb(r, g, 255))),
                    steps = 254,
                    onChange = { onRgbChange(r, g, it.roundToInt()) },
                )
            } else {
                val satPct = (hsv[1] * 100f).roundToInt()
                val valPct = (hsv[2] * 100f).roundToInt()

                PickerChannelSlider(
                    title = stringResource(R.string.saturation),
                    value = hsv[1] * 100f,
                    range = 0f..100f,
                    valueLabel = stringResource(R.string.percent_value, satPct),
                    colors = listOf(
                        Color(AndroidColor.HSVToColor(floatArrayOf(hsv[0], 0f, hsv[2]))),
                        Color(AndroidColor.HSVToColor(floatArrayOf(hsv[0], 1f, hsv[2]))),
                    ),
                    onChange = { onHsvChange(hsv.copyOf().also { c -> c[1] = it / 100f }) },
                )

                PickerChannelSlider(
                    title = stringResource(R.string.brightness),
                    value = hsv[2] * 100f,
                    range = 0f..100f,
                    valueLabel = stringResource(R.string.percent_value, valPct),
                    colors = listOf(
                        Color.Black,
                        Color(AndroidColor.HSVToColor(floatArrayOf(hsv[0], hsv[1], 1f))),
                    ),
                    onChange = { onHsvChange(hsv.copyOf().also { c -> c[2] = it / 100f }) },
                )
            }
        }
    }
}

@Composable
internal fun PickerChannelSlider(
    title: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueLabel: String,
    colors: List<Color>,
    steps: Int = 0,
    onChange: (Float) -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val haptic = LocalHapticFeedback.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = title,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ) {
                Text(
                    text = valueLabel,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            steps = steps,
            onValueChangeFinished = { haptic.performHapticFeedback(HapticFeedbackType.SegmentTick) },
            interactionSource = interaction,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp),
            thumb = {
                SliderDefaults.Thumb(
                    interactionSource = interaction,
                    colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.onSurface),
                    thumbSize = DpSize(6.dp, 40.dp),
                    modifier = Modifier.border(
                        1.dp,
                        MaterialTheme.colorScheme.surface,
                        RoundedCornerShape(3.dp),
                    ),
                )
            },
            track = {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(20.dp)
                ) {
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            if (layoutDirection == LayoutDirection.Rtl) colors.reversed() else colors
                        ),
                        cornerRadius = CornerRadius(size.height / 2f),
                    )
                }
            },
        )
    }
}

@Composable
private fun PickerImageCanvas(
    bitmap: Bitmap,
    onColor: (Int) -> Unit,
) {
    var bounds by remember { mutableStateOf(IntSize.Zero) }
    var selectedPoint by remember(bitmap) { mutableStateOf<Offset?>(null) }
    val haptic = LocalHapticFeedback.current
    val currentOnColor by rememberUpdatedState(onColor)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(260.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .onSizeChanged { bounds = it }
            .pointerInput(bitmap, bounds) {
                detectTapGestures { point ->
                    if (bounds.width == 0 || bounds.height == 0) return@detectTapGestures
                    val scale = minOf(
                        bounds.width.toFloat() / bitmap.width,
                        bounds.height.toFloat() / bitmap.height,
                    )
                    val x = (point.x - (bounds.width - bitmap.width * scale) / 2) / scale
                    val y = (point.y - (bounds.height - bitmap.height * scale) / 2) / scale
                    if (x >= 0 && y >= 0 && x < bitmap.width && y < bitmap.height) {
                        selectedPoint = Offset(x / bitmap.width, y / bitmap.height)
                        currentOnColor(bitmap.getPixel(x.toInt(), y.toInt()))
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                }
            }
    ) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = stringResource(R.string.image_palette),
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )
        Canvas(modifier = Modifier.fillMaxSize()) {
            selectedPoint?.let { point ->
                val scale = minOf(size.width / bitmap.width, size.height / bitmap.height)
                val center = Offset(
                    x = (size.width - bitmap.width * scale) / 2 + point.x * bitmap.width * scale,
                    y = (size.height - bitmap.height * scale) / 2 + point.y * bitmap.height * scale,
                )
                drawCircle(Color.Black, 12.dp.toPx(), center, style = Stroke(5.dp.toPx()))
                drawCircle(Color.White, 12.dp.toPx(), center, style = Stroke(2.dp.toPx()))
            }
        }
    }
}

private fun formatHex(color: Int, showAlpha: Boolean): String {
    return if (showAlpha) {
        String.format(Locale.ROOT, "%08X", color)
    } else {
        String.format(Locale.ROOT, "%06X", color and 0x00FFFFFF)
    }
}

internal fun parsePickerHex(value: String, showAlpha: Boolean): Int? {
    val clean = value.trim().removePrefix("#")
    if (clean.length != 6 && !(showAlpha && clean.length == 8)) return null
    if (!clean.all { it in '0'..'9' || it in 'A'..'F' || it in 'a'..'f' }) return null
    val bits = clean.toLong(16).toInt()
    return if (clean.length == 6) bits or 0xFF000000.toInt() else bits
}

private fun loadWallpaperBitmap(context: Context): Pair<Bitmap?, List<Int>> {
    val wm = WallpaperManager.getInstance(context)
    val colors = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
        runCatching { wm.getWallpaperColors(WallpaperManager.FLAG_SYSTEM) }
            .getOrNull()?.let { colors ->
                listOfNotNull(colors.primaryColor, colors.secondaryColor, colors.tertiaryColor)
                    .map { it.toArgb() }
                    .distinct()
            }.orEmpty()
    } else {
        emptyList()
    }
    // Android can deny access to the drawable while still providing its colors.
    val bitmap = runCatching {
        wm.drawable?.let { drawable ->
            val width = drawable.intrinsicWidth.coerceAtLeast(1)
            val height = drawable.intrinsicHeight.coerceAtLeast(1)
            val scale = minOf(1200f / maxOf(width, height), 1f)
            val targetWidth = (width * scale).toInt().coerceAtLeast(1)
            val targetHeight = (height * scale).toInt().coerceAtLeast(1)
            Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888).also {
                drawable.setBounds(0, 0, targetWidth, targetHeight)
                drawable.draw(android.graphics.Canvas(it))
            }
        }
    }.getOrNull()
    return bitmap to colors
}

private fun decodeUriBitmap(context: Context, uri: Uri): Bitmap? {
    return try {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeStream(stream, null, bounds)
            val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
            var sampleSize = 1
            while (maxDim / sampleSize > 1200) {
                sampleSize *= 2
            }
            context.contentResolver.openInputStream(uri)?.use { innerStream ->
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                BitmapFactory.decodeStream(innerStream, null, opts)
            }
        }
    } catch (_: Exception) {
        null
    }
}
