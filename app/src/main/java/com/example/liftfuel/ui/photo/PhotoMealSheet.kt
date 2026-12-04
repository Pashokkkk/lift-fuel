package com.example.liftfuel.ui.photo

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.liftfuel.R
import com.example.liftfuel.data.local.entity.Confidence
import com.example.liftfuel.data.local.entity.MealType
import com.example.liftfuel.data.local.entity.PhotoStatus
import com.example.liftfuel.ui.common.parseDecimal
import com.example.liftfuel.ui.common.sanitizeDecimal
import com.example.liftfuel.ui.components.AmberButton
import com.example.liftfuel.ui.components.ChoicePill
import com.example.liftfuel.ui.components.GhostButton
import com.example.liftfuel.ui.components.LfCard
import com.example.liftfuel.ui.components.LfTextField
import com.example.liftfuel.ui.components.StatTile
import com.example.liftfuel.ui.components.formatInt
import com.example.liftfuel.ui.components.formatKg
import com.example.liftfuel.ui.components.mealTypeLabel
import com.example.liftfuel.ui.theme.Amber
import com.example.liftfuel.ui.theme.AmberContainer
import com.example.liftfuel.ui.theme.CarbsColor
import com.example.liftfuel.ui.theme.Danger
import com.example.liftfuel.ui.theme.FatColor
import com.example.liftfuel.ui.theme.Outline
import com.example.liftfuel.ui.theme.ProteinColor
import com.example.liftfuel.ui.theme.Surface
import com.example.liftfuel.ui.theme.SurfaceHigh
import com.example.liftfuel.ui.theme.TextPrimary
import com.example.liftfuel.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Where the camera app writes the photo (shared through FileProvider, see res/xml/file_paths.xml). */
fun cameraOutputUri(context: Context): Uri {
    val dir = File(context.cacheDir, "camera").apply { mkdirs() }
    val file = File(dir, "meal_${System.currentTimeMillis()}.jpg")
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
}

/** Meal photo: choose → (analysing) → check the foods → save to the diary. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhotoMealSheet(
    state: PhotoMealUiState,
    onCamera: () -> Unit,
    onGallery: () -> Unit,
    onRetry: () -> Unit,
    onMealTypeChange: (MealType) -> Unit,
    onUpdateItem: (id: Long, name: String, grams: Double) -> Unit,
    onDeleteItem: (id: Long) -> Unit,
    onSave: () -> Unit,
    onDiscard: () -> Unit,
    onDismiss: () -> Unit,
) {
    var editing by remember { mutableStateOf<PhotoItemUi?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Surface,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .imePadding()
                .padding(horizontal = 20.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Text(stringResource(R.string.photo_title), style = MaterialTheme.typography.titleLarge, color = TextPrimary)
            Spacer(Modifier.height(12.dp))
            when {
                state.choosing -> ChooseStep(state, onCamera, onGallery)
                state.isImporting -> Busy(stringResource(R.string.photo_preparing))
                else -> ResultStep(state, onRetry, onMealTypeChange, onEdit = { editing = it }, onSave, onDiscard)
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    editing?.let { item ->
        PhotoItemDialog(
            item = item,
            onDismiss = { editing = null },
            onSave = { name, grams ->
                onUpdateItem(item.id, name, grams)
                editing = null
            },
            onDelete = {
                onDeleteItem(item.id)
                editing = null
            },
        )
    }
}

@Composable
private fun ChooseStep(state: PhotoMealUiState, onCamera: () -> Unit, onGallery: () -> Unit) {
    Text(stringResource(R.string.photo_intro), style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
    Spacer(Modifier.height(16.dp))
    AmberButton(
        text = stringResource(R.string.photo_take),
        onClick = onCamera,
        icon = R.drawable.ic_camera,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(10.dp))
    GhostButton(
        text = stringResource(R.string.photo_gallery),
        onClick = onGallery,
        icon = R.drawable.ic_image,
        modifier = Modifier.fillMaxWidth(),
    )
    if (state.importFailed) {
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.photo_import_failed), style = MaterialTheme.typography.bodyMedium, color = Danger)
    }
    if (state.demoAnalyzer) {
        Spacer(Modifier.height(16.dp))
        DemoNote()
    }
}

@Composable
private fun ResultStep(
    state: PhotoMealUiState,
    onRetry: () -> Unit,
    onMealTypeChange: (MealType) -> Unit,
    onEdit: (PhotoItemUi) -> Unit,
    onSave: () -> Unit,
    onDiscard: () -> Unit,
) {
    state.photoPath?.let { PhotoPreview(it) }
    Spacer(Modifier.height(14.dp))
    when (state.status) {
        null, PhotoStatus.ANALYZING -> Busy(stringResource(R.string.photo_analyzing))
        PhotoStatus.PENDING -> Problem(
            stringResource(if (state.serverBusy) R.string.photo_busy else R.string.photo_pending),
            onRetry,
            onDiscard,
            details = state.errorMessage,
        )
        PhotoStatus.FAILED -> Problem(
            stringResource(R.string.photo_failed, state.errorMessage ?: "—"),
            onRetry,
            onDiscard,
        )
        PhotoStatus.READY, PhotoStatus.SAVED -> Review(state, onMealTypeChange, onEdit, onSave, onDiscard)
    }
}

@Composable
private fun Review(
    state: PhotoMealUiState,
    onMealTypeChange: (MealType) -> Unit,
    onEdit: (PhotoItemUi) -> Unit,
    onSave: () -> Unit,
    onDiscard: () -> Unit,
) {
    if (state.isDemoResult) {
        DemoNote()
        Spacer(Modifier.height(12.dp))
    }
    if (state.items.isEmpty()) {
        Text(stringResource(R.string.photo_nothing_found), style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
    } else {
        Text(stringResource(R.string.photo_check_hint), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        Spacer(Modifier.height(8.dp))
        LfCard {
            state.items.forEachIndexed { index, item ->
                if (index > 0) HorizontalDivider(color = Outline)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onEdit(item) }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(item.name, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        Text(
                            stringResource(
                                R.string.photo_item_line,
                                formatKg(item.grams),
                                formatInt(item.proteinG),
                                formatInt(item.fatG),
                                formatInt(item.carbsG),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            stringResource(R.string.photo_item_kcal, formatInt(item.kcal)),
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                        )
                        ConfidenceLabel(item.confidence)
                    }
                }
            }
        }
    }
    state.notes?.let {
        Spacer(Modifier.height(8.dp))
        Text(it, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
    }
    Spacer(Modifier.height(16.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatTile(formatInt(state.totals.kcal), stringResource(R.string.unit_kcal), Modifier.weight(1f))
        StatTile(formatInt(state.totals.proteinG), stringResource(R.string.macro_protein), Modifier.weight(1f), ProteinColor)
        StatTile(formatInt(state.totals.fatG), stringResource(R.string.macro_fat), Modifier.weight(1f), FatColor)
        StatTile(formatInt(state.totals.carbsG), stringResource(R.string.macro_carbs_short), Modifier.weight(1f), CarbsColor)
    }
    Spacer(Modifier.height(16.dp))
    Text(stringResource(R.string.add_food_meal).uppercase(), style = MaterialTheme.typography.labelLarge, color = TextSecondary)
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        MealType.entries.forEach { type ->
            ChoicePill(
                text = mealTypeLabel(type),
                selected = state.mealType == type,
                onClick = { onMealTypeChange(type) },
                modifier = Modifier.weight(1f),
            )
        }
    }
    Spacer(Modifier.height(20.dp))
    AmberButton(
        text = stringResource(R.string.photo_save),
        onClick = onSave,
        enabled = state.canSave,
        modifier = Modifier.fillMaxWidth(),
    )
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        TextButton(onClick = onDiscard) { Text(stringResource(R.string.photo_discard), color = Danger) }
    }
}

@Composable
private fun Busy(text: String) {
    Row(Modifier.padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(color = Amber, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
    }
}

@Composable
private fun Problem(text: String, onRetry: () -> Unit, onDiscard: () -> Unit, details: String? = null) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
    details?.let {
        Spacer(Modifier.height(6.dp))
        Text(stringResource(R.string.photo_error_details, it), style = MaterialTheme.typography.bodySmall, color = Amber)
    }
    Spacer(Modifier.height(12.dp))
    AmberButton(text = stringResource(R.string.barcode_retry), onClick = onRetry, modifier = Modifier.fillMaxWidth())
    TextButton(onClick = onDiscard) { Text(stringResource(R.string.photo_discard), color = Danger) }
}

@Composable
private fun DemoNote() {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(AmberContainer)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_sparkle), contentDescription = null, tint = Amber, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text(stringResource(R.string.photo_demo_note), style = MaterialTheme.typography.bodySmall, color = TextPrimary)
    }
}

@Composable
private fun ConfidenceLabel(confidence: Confidence) {
    val (text, color) = when (confidence) {
        Confidence.HIGH -> stringResource(R.string.confidence_high) to TextSecondary
        Confidence.MEDIUM -> stringResource(R.string.confidence_medium) to TextSecondary
        Confidence.LOW -> stringResource(R.string.confidence_low) to Amber
    }
    Text(text, style = MaterialTheme.typography.labelSmall, color = color)
}

/** The photo, decoded off the main thread. */
@Composable
private fun PhotoPreview(path: String) {
    val bitmap by produceState<ImageBitmap?>(initialValue = null, path) {
        value = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(path)?.asImageBitmap() }
    }
    Box(
        Modifier
            .fillMaxWidth()
            .height(190.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(SurfaceHigh),
        contentAlignment = Alignment.Center,
    ) {
        val image = bitmap
        if (image != null) {
            Image(image, contentDescription = stringResource(R.string.photo_title), contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().height(190.dp))
        } else {
            Icon(painterResource(R.drawable.ic_camera), contentDescription = null, tint = TextSecondary)
        }
    }
}

/** Fix the name or the portion of one food; calories follow the portion. */
@Composable
private fun PhotoItemDialog(
    item: PhotoItemUi,
    onDismiss: () -> Unit,
    onSave: (name: String, grams: Double) -> Unit,
    onDelete: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(item.name) }
    var gramsText by rememberSaveable { mutableStateOf(formatKg(item.grams)) }
    val grams = parseDecimal(gramsText)?.takeIf { it > 0 && it <= 3000 }
    val submit: () -> Unit = {
        if (grams != null && name.isNotBlank()) onSave(name, grams)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Surface,
        title = { Text(stringResource(R.string.photo_edit_title), color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                LfTextField(
                    value = name,
                    onValueChange = { name = it.take(60) },
                    label = stringResource(R.string.photo_edit_name),
                    capitalization = KeyboardCapitalization.Sentences,
                )
                LfTextField(
                    value = gramsText,
                    onValueChange = { gramsText = sanitizeDecimal(it) },
                    label = stringResource(R.string.add_food_portion),
                    suffix = stringResource(R.string.unit_g),
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Done,
                    onDone = submit,
                    error = if (gramsText.isNotBlank() && grams == null) stringResource(R.string.photo_edit_grams_error) else null,
                )
                Text(stringResource(R.string.photo_edit_hint), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                TextButton(onClick = onDelete) { Text(stringResource(R.string.photo_remove_item), color = Danger) }
            }
        },
        confirmButton = {
            TextButton(onClick = submit, enabled = grams != null && name.isNotBlank()) {
                Text(stringResource(R.string.action_save), color = Amber)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel), color = TextPrimary) }
        },
    )
}
