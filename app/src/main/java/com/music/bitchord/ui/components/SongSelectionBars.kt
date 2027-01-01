package com.music.bitchord.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.ui.theme.stableStatusBarInsets
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.materials.ExperimentalHazeMaterialsApi
import dev.chrisbanes.haze.materials.HazeMaterials

private val SELECTION_BAR_SHAPE = RoundedCornerShape(24.dp)
private val SELECTION_PILL_SHAPE = CircleShape
private val SELECTION_BAR_MAX_WIDTH = 520.dp
private val SELECTION_DESTRUCTIVE = Color(0xFFFF453A)

/**
 * Produces duplicate-safe, stable keys for every track in [songs].
 * Uses `setVideoId` when present (YouTube playlists), else `localUri`, else `videoId`,
 * appending an occurrence suffix if a list holds the same base key more than once.
 */
fun songSelectionKeys(songs: List<Song>): List<String> {
    val counts = HashMap<String, Int>(songs.size)
    return songs.map { song ->
        val base = song.setVideoId?.takeIf { it.isNotBlank() }?.let { "set:$it" }
            ?: song.localUri?.takeIf { it.isNotBlank() }?.let { "uri:$it" }
            ?: "id:${song.videoId}"
        val occurrence = counts[base] ?: 0
        counts[base] = occurrence + 1
        if (occurrence == 0) base else "$base#$occurrence"
    }
}

/**
 * Holds multi-select state for a song list page (Library / Local Music, Downloads,
 * Liked/Favorites, or Playlist). Owned by the caller so scrolling never disposes it.
 */
@Stable
class SongSelectionState {
    var active by mutableStateOf(false)
        private set
    var busy by mutableStateOf(false)
    var generation by mutableIntStateOf(0)
        private set
    var selectedKeys by mutableStateOf<Set<String>>(emptySet())
        private set

    /** Currently visible rows in display order and their parallel duplicate-safe keys. */
    var visibleSongs by mutableStateOf<List<Song>>(emptyList())
        private set
    var visibleKeys by mutableStateOf<List<String>>(emptyList())
        private set

    val selectedCount: Int
        get() = visibleKeys.count { it in selectedKeys }

    val allSelected: Boolean
        get() = visibleKeys.isNotEmpty() && selectedCount == visibleKeys.size

    fun start() {
        generation++
        active = true
        busy = false
        selectedKeys = emptySet()
    }

    fun startWith(key: String) {
        generation++
        active = true
        busy = false
        selectedKeys = setOf(key)
    }

    fun isSelected(key: String): Boolean = key in selectedKeys

    fun toggle(key: String) {
        if (busy) return
        selectedKeys = if (key in selectedKeys) selectedKeys - key else selectedKeys + key
    }

    fun selectAll() {
        if (busy) return
        selectedKeys = selectedKeys + visibleKeys
    }

    fun deselectAll() {
        if (busy) return
        selectedKeys = selectedKeys - visibleKeys.toSet()
    }

    fun updateVisible(songs: List<Song>, keys: List<String>, validKeys: Set<String>) {
        visibleSongs = songs
        visibleKeys = keys
        if (active && selectedKeys.isNotEmpty()) {
            val retained = selectedKeys.intersect(validKeys)
            if (retained.size != selectedKeys.size) {
                selectedKeys = retained
            }
        }
    }

    /** Returns the currently selected visible songs in exact display order. */
    fun selectedSongs(): List<Song> {
        val out = ArrayList<Song>(selectedKeys.size)
        for (i in visibleSongs.indices) {
            if (visibleKeys.getOrNull(i) in selectedKeys) {
                out.add(visibleSongs[i])
            }
        }
        return out
    }

    fun clear() {
        generation++
        active = false
        busy = false
        selectedKeys = emptySet()
    }
}

/**
 * Shared circular checkbox indicator used on multi-selectable song rows and grid cards.
 */
@Composable
fun SelectionCircleCheckbox(
    checked: Boolean,
    activeTint: Color,
    uncheckedTint: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(24.dp)
            .aspectRatio(1f)
            .clip(CircleShape)
            .background(if (checked) activeTint else Color.Transparent)
            .then(
                if (checked) Modifier
                else Modifier.border(1.75.dp, uncheckedTint, CircleShape),
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(15.dp),
            )
        }
    }
}

/** Applies BitChord's Liquid Glass / Haze / solid surface matching the floating nav and top bars. */
@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
private fun Modifier.selectionBarSurface(
    shape: CornerBasedShape,
    hazeState: HazeState,
): Modifier {
    val useGlass = LocalLiquidGlassEnabled.current && isGlassSupported()
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    return when {
        useGlass -> this.liquidGlass(shape = shape)
        reduceDynamicBlur -> this
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface, shape)
            .border(GLASS_EDGE_WIDTH, GLASS_EDGE_COLOR, shape)
        else -> this
            .clip(shape)
            .optimizedHazeEffect(
                state = hazeState,
                style = HazeMaterials.thin(MaterialTheme.colorScheme.surface),
            )
            .border(GLASS_EDGE_WIDTH, GLASS_EDGE_COLOR, shape)
    }
}

/**
 * Top bar replacing [FrostedTopBar] while song multi-select is active:
 * Cancel (`X`), live count (`N selected`), and `Select all` / `Deselect all` toggle.
 */
@Composable
fun SongSelectionTopBar(
    selection: SongSelectionState,
    hazeState: HazeState,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberHaptics()
    val useGlass = LocalLiquidGlassEnabled.current && isGlassSupported()
    val contentColor = if (useGlass) glassContentColor() else MaterialTheme.colorScheme.onSurface
    val count = selection.selectedCount
    val allSelected = selection.allSelected
    val hasItems = selection.visibleKeys.isNotEmpty()

    Row(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(stableStatusBarInsets())
            .height(TopBarContentHeight)
            .padding(horizontal = PAGE_GUTTER),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Leading X / Cancel circle matching FrostedTopBar's floating back circle.
        Box(
            modifier = Modifier
                .size(40.dp)
                .selectionBarSurface(SELECTION_PILL_SHAPE, hazeState)
                .clickable(role = Role.Button) {
                    haptics.play(Haptic.Select)
                    selection.clear()
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = stringResource(R.string.cancel),
                tint = contentColor,
                modifier = Modifier.size(20.dp),
            )
        }

        // Centered live count pill.
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .selectionBarSurface(SELECTION_PILL_SHAPE, hazeState)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.queue_selected_count, count),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // Trailing Select all / Deselect all pill.
        Box(
            modifier = Modifier
                .selectionBarSurface(SELECTION_PILL_SHAPE, hazeState)
                .clickable(enabled = hasItems && !selection.busy, role = Role.Button) {
                    haptics.play(Haptic.Select)
                    if (allSelected) selection.deselectAll() else selection.selectAll()
                }
                .alpha(if (hasItems && !selection.busy) 1f else 0.4f)
                .padding(horizontal = 14.dp, vertical = 9.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(if (allSelected) R.string.deselect_all else R.string.select_all),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = contentColor,
                maxLines = 1,
            )
        }
    }
}

/**
 * Floating bottom action bar for multi-selected songs, matching BitChord's
 * Liquid Glass / QueueSelectionBar styling.
 */
@Composable
fun SongSelectionBottomBar(
    selection: SongSelectionState,
    hazeState: HazeState,
    onAddToPlaylist: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    modifier: Modifier = Modifier,
    removeLabel: String? = null,
    removeIcon: ImageVector = SfIcons.Trash,
    onRemove: (() -> Unit)? = null,
    reduceAnimation: Boolean = false,
) {
    val useGlass = LocalLiquidGlassEnabled.current && isGlassSupported()
    val contentColor = if (useGlass) glassContentColor() else MaterialTheme.colorScheme.onSurface

    AnimatedVisibility(
        visible = selection.active,
        enter = if (reduceAnimation) EnterTransition.None else
            slideInVertically { it } + expandVertically() + fadeIn(),
        exit = if (reduceAnimation) ExitTransition.None else
            slideOutVertically { it } + shrinkVertically() + fadeOut(),
        label = "song-selection-bar",
        modifier = modifier,
    ) {
        val enabled = selection.selectedCount > 0 && !selection.busy
        Box(
            modifier = Modifier
                .widthIn(max = SELECTION_BAR_MAX_WIDTH)
                .fillMaxWidth()
                .windowInsetsPadding(floatingBarInsets)
                .padding(horizontal = NAV_BAR_GUTTER, vertical = NAV_BAR_LIFT),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectionBarSurface(SELECTION_BAR_SHAPE, hazeState)
                    .clickable(onClick = {})
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SelectionBulkButton(
                    icon = SfIcons.AddToPlaylist,
                    label = stringResource(R.string.add_to_playlist),
                    tint = contentColor,
                    enabled = enabled,
                    onClick = onAddToPlaylist,
                )
                SelectionBulkButton(
                    icon = SfIcons.PlayNext,
                    label = stringResource(R.string.play_next),
                    tint = contentColor,
                    enabled = enabled,
                    onClick = onPlayNext,
                )
                SelectionBulkButton(
                    icon = SfIcons.PlayLast,
                    label = stringResource(R.string.add_to_queue),
                    tint = contentColor,
                    enabled = enabled,
                    onClick = onAddToQueue,
                )
                if (removeLabel != null && onRemove != null) {
                    SelectionBulkButton(
                        icon = removeIcon,
                        label = removeLabel,
                        tint = SELECTION_DESTRUCTIVE,
                        enabled = enabled,
                        onClick = onRemove,
                    )
                }
            }
        }
    }
}

@Composable
private fun RowScope.SelectionBulkButton(
    icon: ImageVector,
    label: String,
    tint: Color,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val labelStyle = MaterialTheme.typography.labelMedium
    Column(
        modifier = Modifier
            .weight(1f)
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .alpha(if (enabled) 1f else 0.38f)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(22.dp),
        )
        BasicText(
            text = label,
            style = labelStyle.copy(color = tint, textAlign = TextAlign.Center),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = labelStyle.fontSize),
        )
    }
}
