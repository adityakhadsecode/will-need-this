package com.willneedthis.app.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.willneedthis.app.R
import com.willneedthis.app.core.audio.VoicePlayer
import com.willneedthis.app.core.database.entities.ItemWithRelations
import com.willneedthis.app.core.database.entities.SavedItemEntity
import com.willneedthis.app.core.database.entities.VoiceNoteEntity
import com.willneedthis.app.domain.model.AiStatus
import com.willneedthis.app.domain.model.ItemType
import com.willneedthis.app.presentation.theme.Wnt
import com.willneedthis.app.presentation.theme.WntShapes
import com.willneedthis.app.presentation.theme.WntType
import com.willneedthis.app.presentation.util.Formatters
import com.willneedthis.app.presentation.util.iconRes

/** Display helpers shared by every surface that shows an item. */
object ItemText {

    fun title(item: SavedItemEntity): String =
        item.title?.takeIf { it.isNotBlank() }
            ?: item.fileName
            ?: Formatters.shortUrl(item.url)
            ?: item.sharedText?.lineSequence()?.firstOrNull { it.isNotBlank() }?.take(90)
            ?: item.userNote?.take(90)
            ?: item.type.label

    fun badge(full: ItemWithRelations): String {
        val item = full.item
        val extra = when {
            item.type == ItemType.IMAGE && !item.ocrText.isNullOrBlank() -> "Text found"
            item.mediaDurationMs != null && item.mediaDurationMs > 0 -> Formatters.duration(item.mediaDurationMs)
            item.type == ItemType.VOICE_MEMO -> full.voiceNote?.durationMs?.let(Formatters::duration)
            item.type == ItemType.DOCUMENT -> item.fileName?.substringAfterLast('.', "")?.uppercase()?.takeIf { it.length in 1..5 }
            else -> null
        }
        return if (extra != null) "${item.type.label} · $extra" else item.type.label
    }

    /** The person's own words win: typed note, then what they said, then what the AI understood. */
    fun quote(full: ItemWithRelations): String? =
        full.item.userNote?.takeIf { it.isNotBlank() }
            ?: full.voiceNote?.transcript?.takeIf { it.isNotBlank() }
            ?: full.item.aiIntent?.takeIf { it.isNotBlank() }

    fun subtitle(full: ItemWithRelations): Pair<String, Boolean>? {
        val item = full.item
        if (item.type == ItemType.IMAGE && !item.ocrText.isNullOrBlank()) {
            return "OCR: " + item.ocrText.replace(Regex("\\s+"), " ").take(48) to true
        }
        val text = when {
            item.author != null -> item.author
            item.url != null -> Formatters.shortUrl(item.url)
            item.fileSize != null -> Formatters.bytes(item.fileSize)
            else -> item.aiSummary
        }
        return text?.let { it to false }
    }
}

@Composable
fun ItemCard(
    full: ItemWithRelations,
    voice: VoicePlayer.State,
    onClick: () -> Unit,
    onToggleVoice: (VoiceNoteEntity) -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
) {
    val c = Wnt.colors
    val item = full.item
    WntCard(modifier = modifier.fillMaxWidth(), onClick = onClick, onLongClick = onLongClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Pill(ItemText.badge(full), icon = item.type.iconRes, height = 28.dp)
            Box(Modifier.weight(1f))
            Text(Formatters.relative(item.createdAt), style = WntType.caption, color = c.text3)
        }
        Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            ItemThumbnail(item, size = 66.dp)
            Column(Modifier.padding(start = 12.dp).weight(1f)) {
                Text(
                    ItemText.title(item),
                    style = WntType.cardTitle,
                    color = c.text1,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                ItemText.subtitle(full)?.let { (text, mono) ->
                    Text(
                        text,
                        style = if (mono) WntType.mono else WntType.bodySmall,
                        color = c.text2,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 3.dp),
                    )
                }
            }
        }
        ItemText.quote(full)?.let { quote ->
            IntentBox(quote, modifier = Modifier.padding(top = 12.dp), maxLines = 2)
        }
        Row(
            Modifier.padding(top = 12.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (full.folder != null) {
                Pill(full.folder.name, icon = R.drawable.ic_folder, style = PillStyle.Neutral, textStyle = WntType.chip.copy(color = c.text1), height = 32.dp)
            } else {
                Pill("Unsorted", icon = R.drawable.ic_inbox, style = PillStyle.Dashed, height = 32.dp)
            }
            Box(Modifier.weight(1f)) {
                when {
                    item.processingStep != null -> SpinnerLine(item.processingStep, color = c.text3)
                    item.aiStatus == AiStatus.FAILED -> Text("Not organized yet", style = WntType.caption, color = c.text3, maxLines = 1)
                    full.tagNames.isNotEmpty() -> Text(
                        full.tagNames.take(2).joinToString(" · ") { "#$it" },
                        style = WntType.caption.copy(fontSize = WntType.chip.fontSize),
                        color = c.text3,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            full.voiceNote?.takeIf { it.hasAudio }?.let { note ->
                val playing = voice.key == note.id && voice.isPlaying
                PlayPill(
                    durationMs = note.durationMs,
                    playing = playing,
                    positionMs = if (voice.key == note.id) voice.positionMs else 0,
                    onClick = { onToggleVoice(note) },
                )
            }
        }
    }
}

/** Two-column grid tile: image first, then title and folder. */
@Composable
fun ItemGridTile(full: ItemWithRelations, onClick: () -> Unit, modifier: Modifier = Modifier, onLongClick: (() -> Unit)? = null) {
    val c = Wnt.colors
    val item = full.item
    Column(
        modifier = modifier
            .pressable(pressedScale = 0.97f, onLongClick = onLongClick, onClick = onClick)
            .clip(WntShapes.card)
            .background(c.surface)
            .border(1.dp, c.border, WntShapes.card)
            .padding(8.dp),
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f).clip(WntShapes.inner).background(c.surface2),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(item.type.iconRes), contentDescription = null, tint = c.text3, modifier = Modifier.size(30.dp))
            item.previewModel()?.let { model ->
                AsyncImage(model = model, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
            Box(Modifier.align(Alignment.TopStart).padding(6.dp)) {
                Pill(item.type.label, icon = item.type.iconRes, height = 24.dp, style = PillStyle.Neutral, textStyle = WntType.caption)
            }
        }
        Text(
            ItemText.title(item),
            style = WntType.bodyStrong.copy(fontSize = WntType.bodySmall.fontSize, lineHeight = WntType.bodySmall.lineHeight),
            color = c.text1,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp),
        )
        Text(
            full.folder?.name ?: "Unsorted",
            style = WntType.caption,
            color = c.text3,
            maxLines = 1,
            modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 2.dp, bottom = 4.dp),
        )
    }
}

/** Compact result row (secondary Ask results, pickers). Rows highlight on press. */
@Composable
fun CompactItemRow(full: ItemWithRelations, detail: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = Wnt.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(WntShapes.card)
            .background(c.surface)
            .border(1.dp, c.border, WntShapes.card)
            .rowClickable(onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ItemThumbnail(full.item, size = 44.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(ItemText.title(full.item), style = WntType.bodyStrong, color = c.text1, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detail, style = WntType.caption, color = c.text2, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null, tint = c.text3, modifier = Modifier.size(18.dp))
    }
}

/** Placeholder with the same shape as [ItemCard], shown while the first page loads. */
@Composable
fun ItemCardSkeleton(modifier: Modifier = Modifier) {
    val c = Wnt.colors
    WntCard(modifier = modifier.fillMaxWidth()) {
        Box(Modifier.size(width = 130.dp, height = 26.dp).clip(WntShapes.pill).background(c.surface2))
        Row(Modifier.padding(top = 12.dp)) {
            Box(Modifier.size(66.dp).clip(WntShapes.inner).background(c.surface2))
            Column(Modifier.padding(start = 12.dp).weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.fillMaxWidth(0.9f).height(14.dp).clip(WntShapes.pill).background(c.surface2))
                Box(Modifier.fillMaxWidth(0.6f).height(14.dp).clip(WntShapes.pill).background(c.surface2))
                Box(Modifier.width(90.dp).height(12.dp).clip(WntShapes.pill).background(c.surface2))
            }
        }
        Box(Modifier.padding(top = 12.dp).fillMaxWidth().height(44.dp).clip(WntShapes.inner).background(c.surface2))
    }
}
