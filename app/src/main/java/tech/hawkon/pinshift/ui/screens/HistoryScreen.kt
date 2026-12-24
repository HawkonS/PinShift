package tech.hawkon.pinshift.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import tech.hawkon.pinshift.PinShiftApplication
import tech.hawkon.pinshift.core.model.Place
import tech.hawkon.pinshift.core.model.SearchEntry
import tech.hawkon.pinshift.ui.components.EmptyState
import tech.hawkon.pinshift.ui.components.MessageDialog
import tech.hawkon.pinshift.ui.components.PinShiftTopBar
import tech.hawkon.pinshift.ui.theme.LocalPinShiftColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.flow.collectLatest

private enum class HistoryTab { COORDINATES, SEARCHES }

private enum class ClearTarget { PLACES, SEARCHES }

private const val HISTORY_PAGE_SIZE = 30
private val HistoryRowHeight = 80.dp

@Composable
fun HistoryScreen(
    app: PinShiftApplication,
    onChoosePlace: (Place) -> Unit,
    onSearchKeyword: (String) -> Unit,
    onOpenPermissions: () -> Unit,
) {
    val settings by app.store.settings.collectAsStateWithLifecycle()
    val history by app.store.history.collectAsStateWithLifecycle()
    var selectedTab by rememberSaveable { mutableStateOf(HistoryTab.COORDINATES) }
    var pendingClear by remember { mutableStateOf<ClearTarget?>(null) }
    var retentionDialogVisible by remember { mutableStateOf(false) }
    var recordQuery by rememberSaveable { mutableStateOf("") }

    val query = recordQuery.trim()
    val places = remember(history.places, query) {
        if (query.isEmpty()) {
            history.places
        } else {
            history.places.filter { it.matches(query) }
        }
    }
    val searches = remember(history.searches, query) {
        if (query.isEmpty()) {
            history.searches
        } else {
            history.searches.filter { it.keyword.contains(query, ignoreCase = true) }
        }
    }
    val showingPlaces = selectedTab == HistoryTab.COORDINATES
    val recordCount = if (showingPlaces) places.size else searches.size
    val totalCount = if (showingPlaces) history.places.size else history.searches.size

    val listState = rememberLazyListState()
    var visibleCount by rememberSaveable(selectedTab, query) {
        mutableIntStateOf(HISTORY_PAGE_SIZE)
    }
    val displayedPlaces = remember(places, visibleCount) { places.take(visibleCount) }
    val displayedSearches = remember(searches, visibleCount) { searches.take(visibleCount) }

    LaunchedEffect(selectedTab, query, listState) {
        listState.scrollToItem(0)
    }
    LaunchedEffect(listState, selectedTab, query, recordCount, showingPlaces) {
        snapshotFlow {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            val loaded = minOf(visibleCount, recordCount)
            loaded < recordCount && lastVisible >= loaded - 3
        }.collectLatest { nearEnd ->
            if (nearEnd) {
                visibleCount = minOf(visibleCount + HISTORY_PAGE_SIZE, recordCount)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding(),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            PinShiftTopBar(
                title = "历史记录",
                showStatus = true,
                onOpenPermissions = onOpenPermissions,
            )

            HistoryTabSwitcher(
                selectedTab = selectedTab,
                onSelect = { tab ->
                    if (tab != selectedTab) {
                        selectedTab = tab
                        recordQuery = ""
                    }
                },
            )

            HistorySearchBar(
                query = recordQuery,
                onQueryChange = { recordQuery = it },
                placeholder = if (showingPlaces) "搜索位置记录" else "搜索关键词",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (query.isEmpty()) "共 $totalCount 条" else "找到 $recordCount 条",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.weight(1f))
                TextButton(
                    onClick = {
                        pendingClear = if (showingPlaces) {
                            ClearTarget.PLACES
                        } else {
                            ClearTarget.SEARCHES
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                ) {
                    Text(
                        if (showingPlaces) {
                            if (query.isEmpty()) "清空位置历史" else "清空全部位置历史"
                        } else {
                            if (query.isEmpty()) "清空搜索历史" else "清空全部搜索历史"
                        },
                    )
                }
            }

            if (recordCount == 0) {
                val emptyTitle = when {
                    query.isNotEmpty() -> "没有匹配的记录"
                    showingPlaces -> "暂无位置记录"
                    else -> "暂无搜索历史"
                }
                val emptyBody = when {
                    query.isNotEmpty() -> "换个关键词试试。"
                    showingPlaces -> "输入坐标、点击地图或选择地点后，会保存在这里。"
                    else -> "搜索地点后，关键词会保存在这里。"
                }
                val emptyIcon = when {
                    query.isNotEmpty() -> Icons.Outlined.Search
                    showingPlaces -> Icons.Outlined.LocationOn
                    else -> Icons.Outlined.History
                }
                EmptyState(
                    icon = emptyIcon,
                    title = emptyTitle,
                    body = emptyBody,
                    modifier = Modifier.weight(1f),
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
                ) {
                    if (showingPlaces) {
                        items(displayedPlaces, key = { it.id }) { place ->
                            PlaceHistoryRow(
                                place = place,
                                onChoose = { onChoosePlace(place) },
                                onToggleFavorite = {
                                    app.store.setPlaceFavorite(place.id, !place.favorite)
                                },
                                onRemove = { app.store.removePlace(place.id) },
                            )
                            if (place != displayedPlaces.last()) {
                                HistoryDivider()
                            }
                        }
                    } else {
                        items(displayedSearches, key = { it.keyword }) { entry ->
                            SearchHistoryRow(
                                entry = entry,
                                onSearch = { onSearchKeyword(entry.keyword) },
                                onToggleFavorite = {
                                    app.store.setSearchFavorite(entry.keyword, !entry.favorite)
                                },
                                onRemove = { app.store.removeSearch(entry.keyword) },
                            )
                            if (entry != displayedSearches.last()) {
                                HistoryDivider()
                            }
                        }
                    }
                    if (visibleCount < recordCount) {
                        item(key = "history-paging") {
                            Text(
                                text = "已显示 ${minOf(visibleCount, recordCount)} / $recordCount 条，继续上滑加载更多",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 16.dp),
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
        Surface(
            onClick = { retentionDialogVisible = true },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
            ),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Outlined.HourglassEmpty,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "保留 ${settings.historyRetentionDays} 天",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }

    pendingClear?.let { target ->
        val isPlaces = target == ClearTarget.PLACES
        val clearableNow = if (isPlaces) {
            history.places.count { !it.favorite }
        } else {
            history.searches.count { !it.favorite }
        }
        if (clearableNow == 0) {
            MessageDialog(
                title = if (isPlaces) "没有可清空的位置历史" else "没有可清空的搜索历史",
                message = if (isPlaces) {
                    "已收藏的位置会永久保留，目前没有未收藏的位置记录可清空。"
                } else {
                    "已收藏的搜索关键词会永久保留，目前没有未收藏的搜索记录可清空。"
                },
                onConfirm = { pendingClear = null },
            )
        } else {
            MessageDialog(
                title = if (isPlaces) {
                    if (query.isEmpty()) "清空位置历史？" else "清空全部位置历史？"
                } else {
                    if (query.isEmpty()) "清空搜索历史？" else "清空全部搜索历史？"
                },
                message = if (isPlaces) {
                    if (query.isNotEmpty()) {
                        "当前筛选显示 ${recordCount} 条，但清空会删除位置历史中全部未收藏记录（共 $clearableNow 条），包括未显示的记录；已收藏的记录会保留。若当前选择未收藏，也会一并清除。"
                    } else {
                        "未收藏的位置记录会被删除，已收藏的记录会保留；若当前选择未收藏，也会一并清除。"
                    }
                } else {
                    if (query.isNotEmpty()) {
                        "当前筛选显示 ${recordCount} 条，但清空会删除搜索历史中全部未收藏关键词（共 $clearableNow 条），包括未显示的记录；已收藏的记录会保留。"
                    } else {
                        "未收藏的搜索关键词会被删除，已收藏的记录会保留。"
                    }
                },
                confirmLabel = "清空",
                onConfirm = {
                    if (isPlaces) app.store.clearPlaces() else app.store.clearSearches()
                    pendingClear = null
                },
                dismissLabel = "取消",
                onDismiss = { pendingClear = null },
            )
        }
    }

    if (retentionDialogVisible) {
        RetentionDaysDialog(
            currentDays = settings.historyRetentionDays,
            onDismiss = { retentionDialogVisible = false },
            onSave = { days ->
                app.store.updateSettings { it.copy(historyRetentionDays = days) }
                app.store.pruneHistory()
                retentionDialogVisible = false
            },
        )
    }
}

private fun Place.matches(query: String): Boolean =
    name.contains(query, ignoreCase = true) ||
        address.contains(query, ignoreCase = true) ||
        formatPoint(point.latitude, point.longitude).contains(query, ignoreCase = true)

@Composable
private fun HistoryTabSwitcher(
    selectedTab: HistoryTab,
    onSelect: (HistoryTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val options = listOf(
        Triple(HistoryTab.COORDINATES, "位置历史", Icons.Outlined.LocationOn),
        Triple(HistoryTab.SEARCHES, "搜索历史", Icons.Outlined.Search),
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(15.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        options.forEach { (tab, label, icon) ->
            val active = selectedTab == tab
            Surface(
                onClick = { onSelect(tab) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                color = if (active) MaterialTheme.colorScheme.primary else Color.Transparent,
            ) {
                Row(
                    modifier = Modifier.padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (active) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.secondary
                        },
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = label,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        color = if (active) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
    )
}

@Composable
private fun PlaceHistoryRow(
    place: Place,
    onChoose: () -> Unit,
    onToggleFavorite: () -> Unit,
    onRemove: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(HistoryRowHeight)
            .clickable(onClick = onChoose)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Outlined.LocationOn,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = place.name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (place.address.isNotBlank()) {
                Text(
                    text = place.address,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = "${formatPoint(place.point.latitude, place.point.longitude)} · ${
                    formatShortDateTime(place.createdAtEpochMs)
                }",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        FavoriteIconButton(
            favorite = place.favorite,
            onClick = onToggleFavorite,
            contentDescription = if (place.favorite) "取消收藏该位置" else "收藏该位置",
        )
        IconButton(onClick = onRemove) {
            Icon(
                imageVector = Icons.Outlined.DeleteOutline,
                contentDescription = "删除该位置",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SearchHistoryRow(
    entry: SearchEntry,
    onSearch: () -> Unit,
    onToggleFavorite: () -> Unit,
    onRemove: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(HistoryRowHeight)
            .clickable(onClick = onSearch)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Outlined.Search,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.keyword,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = formatShortDateTime(entry.usedAtEpochMs),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        FavoriteIconButton(
            favorite = entry.favorite,
            onClick = onToggleFavorite,
            contentDescription = if (entry.favorite) {
                "取消收藏该搜索记录"
            } else {
                "收藏该搜索记录"
            },
        )
        IconButton(onClick = onRemove) {
            Icon(
                imageVector = Icons.Outlined.DeleteOutline,
                contentDescription = "删除该搜索记录",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun FavoriteIconButton(
    favorite: Boolean,
    onClick: () -> Unit,
    contentDescription: String,
) {
    IconButton(onClick = onClick) {
        Icon(
            imageVector = if (favorite) Icons.Filled.Star else Icons.Filled.StarBorder,
            contentDescription = contentDescription,
            tint = if (favorite) {
                LocalPinShiftColors.current.warning
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
    }
}

@Composable
private fun HistorySearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.58f),
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier.weight(1f),
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                decorationBox = { innerTextField ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (query.isEmpty()) {
                                Text(
                                    text = placeholder,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                            innerTextField()
                        }
                        if (query.isNotEmpty()) {
                            IconButton(
                                onClick = { onQueryChange("") },
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "清空搜索",
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun RetentionDaysDialog(
    currentDays: Int,
    onDismiss: () -> Unit,
    onSave: (Int) -> Unit,
) {
    var daysText by remember { mutableStateOf(currentDays.toString()) }
    var attempted by remember { mutableStateOf(false) }
    val days = daysText.trim().toIntOrNull()?.takeIf { it in 1..365 }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("保留天数") },
        text = {
            Column {
                OutlinedTextField(
                    value = daysText,
                    onValueChange = { daysText = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("保留天数（1–365）") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = attempted && days == null,
                )
                if (attempted && days == null) {
                    Text(
                        text = "请输入 1 至 365 之间的整数。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "收藏记录会永久保留，不受保留天数、数量上限或清空影响。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                attempted = true
                days?.let(onSave)
            }) { Text("保存") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

fun formatShortDateTime(epochMs: Long): String =
    Instant.ofEpochMilli(epochMs)
        .atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("MM-dd HH:mm", Locale.getDefault()))
