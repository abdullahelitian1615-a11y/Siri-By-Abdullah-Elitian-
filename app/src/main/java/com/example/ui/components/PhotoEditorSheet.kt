package com.example.ui.components

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.theme.InkOnAccent
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.LiquidCyan
import com.example.ui.theme.LiquidMint
import com.example.ui.theme.ObsidianElevated
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.min

enum class CropAspect(val label: String, val ratio: Float?) {
    ORIGINAL("Original", null),
    SQUARE("1:1", 1f),
    FOUR_THREE("4:3", 4f / 3f),
    WIDE("16:9", 16f / 9f)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhotoEditorSheet(
    sourceUri: Uri?,
    onPickAnotherPhoto: () -> Unit,
    onAttachEdited: (Bitmap) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var originalBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var aspect by remember { mutableStateOf(CropAspect.SQUARE) }
    var rotationDeg by remember { mutableIntStateOf(0) }
    var brightness by remember { mutableFloatStateOf(0f) } // -60..60
    var contrast by remember { mutableFloatStateOf(1f) } // 0.6..1.5
    var saveFeedback by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(sourceUri) {
        if (sourceUri != null) {
            originalBitmap = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(sourceUri)?.use { stream ->
                        val decoded = BitmapFactory.decodeStream(stream)
                        decoded?.let { scalePreview(it, 1280) }
                    }
                }.getOrNull()
            }
        }
    }

    val processedBitmap = remember(originalBitmap, aspect, rotationDeg, brightness, contrast) {
        originalBitmap?.let { bmp -> renderEdited(bmp, aspect, rotationDeg, brightness, contrast) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ObsidianElevated
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Crop, contentDescription = null, tint = LiquidCyan)
                    Spacer(Modifier.width(8.dp))
                    Text("Photo Crop Studio", style = MaterialTheme.typography.titleLarge, color = InkPrimary)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = InkSecondary)
                }
            }

            if (processedBitmap == null) {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, tint = LiquidCyan)
                        Text(
                            "Pick any photo using the zero-permission Android Photo Picker to crop, rotate, adjust, save, or ask Emini about it.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = InkSecondary
                        )
                        Button(
                            onClick = onPickAnotherPhoto,
                            modifier = Modifier.testTag("photo_editor_pick_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = LiquidCyan, contentColor = InkOnAccent)
                        ) {
                            Text("Choose Photo")
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.background),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        bitmap = processedBitmap.asImageBitmap(),
                        contentDescription = "Edited photo preview",
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(8.dp),
                        contentScale = ContentScale.Fit
                    )
                }

                // Crop Aspect Ratio Chips
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CropAspect.entries.forEach { mode ->
                        FilterChip(
                            selected = aspect == mode,
                            onClick = { aspect = mode },
                            label = { Text(mode.label, style = MaterialTheme.typography.labelLarge) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = LiquidCyan.copy(alpha = 0.24f),
                                selectedLabelColor = LiquidCyan
                            )
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { rotationDeg = (rotationDeg + 90) % 360 },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.RotateRight, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Rotate 90°")
                    }
                    OutlinedButton(
                        onClick = onPickAnotherPhoto,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Change")
                    }
                }

                Column {
                    Text(
                        "Brightness (${brightness.toInt()})",
                        style = MaterialTheme.typography.labelMedium,
                        color = InkSecondary
                    )
                    Slider(
                        value = brightness,
                        onValueChange = { brightness = it },
                        valueRange = -60f..60f,
                        colors = SliderDefaults.colors(thumbColor = LiquidCyan, activeTrackColor = LiquidCyan)
                    )
                    Text(
                        "Contrast (%.2f×)".format(contrast),
                        style = MaterialTheme.typography.labelMedium,
                        color = InkSecondary
                    )
                    Slider(
                        value = contrast,
                        onValueChange = { contrast = it },
                        valueRange = 0.6f..1.5f,
                        colors = SliderDefaults.colors(thumbColor = LiquidCyan, activeTrackColor = LiquidCyan)
                    )
                }

                saveFeedback?.let { msg ->
                    Text(msg, style = MaterialTheme.typography.bodySmall, color = LiquidMint)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val saved = saveBitmapToGallery(context, processedBitmap)
                            saveFeedback = if (saved) "Saved to Pictures/Emini!" else "Could not save photo."
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("photo_editor_save_button")
                    ) {
                        Icon(Icons.Rounded.SaveAlt, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Save")
                    }
                    Button(
                        onClick = {
                            onAttachEdited(processedBitmap)
                            onDismiss()
                        },
                        modifier = Modifier
                            .weight(1.2f)
                            .testTag("photo_editor_attach_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = LiquidCyan, contentColor = InkOnAccent)
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Send to Emini")
                    }
                }
            }
        }
    }
}

private fun scalePreview(src: Bitmap, maxDim: Int): Bitmap {
    val maxSide = maxOf(src.width, src.height)
    if (maxSide <= maxDim) return src
    val s = maxDim.toFloat() / maxSide.toFloat()
    return Bitmap.createScaledBitmap(
        src,
        (src.width * s).toInt().coerceAtLeast(1),
        (src.height * s).toInt().coerceAtLeast(1),
        true
    )
}

private fun renderEdited(
    src: Bitmap,
    aspect: CropAspect,
    rotationDeg: Int,
    brightness: Float,
    contrast: Float
): Bitmap {
    val rotated = if (rotationDeg != 0) {
        val m = Matrix().apply { postRotate(rotationDeg.toFloat()) }
        Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
    } else src

    val targetRatio = aspect.ratio
    val cropped = if (targetRatio != null) {
        val curRatio = rotated.width.toFloat() / rotated.height.toFloat()
        val (cw, ch) = if (curRatio > targetRatio) {
            (rotated.height * targetRatio).toInt() to rotated.height
        } else {
            rotated.width to (rotated.width / targetRatio).toInt()
        }
        val x = ((rotated.width - cw) / 2).coerceAtLeast(0)
        val y = ((rotated.height - ch) / 2).coerceAtLeast(0)
        Bitmap.createBitmap(rotated, x, y, min(cw, rotated.width - x), min(ch, rotated.height - y))
    } else rotated

    val output = Bitmap.createBitmap(cropped.width, cropped.height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(output)
    val paint = Paint().apply {
        val t = (1f - contrast) * 128f + brightness
        colorFilter = ColorMatrixColorFilter(
            ColorMatrix(
                floatArrayOf(
                    contrast, 0f, 0f, 0f, t,
                    0f, contrast, 0f, 0f, t,
                    0f, 0f, contrast, 0f, t,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
    }
    canvas.drawBitmap(cropped, 0f, 0f, paint)
    return output
}

private fun saveBitmapToGallery(context: Context, bitmap: Bitmap): Boolean {
    return runCatching {
        val filename = "Emini_${System.currentTimeMillis()}.jpg"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, filename)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Emini")
            }
        }
        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: return false
        context.contentResolver.openOutputStream(uri)?.use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
        } ?: return false
        true
    }.getOrDefault(false)
}
