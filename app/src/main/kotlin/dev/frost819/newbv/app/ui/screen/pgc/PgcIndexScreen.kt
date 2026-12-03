package dev.frost819.newbv.app.ui.screen.pgc

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dev.frost819.newbv.app.ui.component.FocusSaver
import dev.frost819.newbv.app.ui.component.ListFooterTip
import dev.frost819.newbv.app.ui.component.TvLazyVerticalGrid
import dev.frost819.newbv.app.ui.component.focusSaverItem
import dev.frost819.newbv.app.ui.component.rememberFocusSaver
import dev.frost819.newbv.app.ui.component.videocard.SeasonCard
import dev.frost819.newbv.app.ui.component.videocard.SeasonCardData
import dev.frost819.newbv.app.ui.navigation.PgcIndexRoute
import dev.frost819.newbv.app.viewmodel.pgc.PgcIndexViewModel
import dev.frost819.newbv.biliapi.entity.pgc.PgcItem
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import androidx.compose.foundation.lazy.itemsIndexed as lazyRowItemsIndexed

/** 进入索引页时焦点落点：第一个筛选行的第一项。 */
private const val INDEX_ENTRY_FOCUS_KEY = "pgc_index_entry"

/** 距列表末尾还有多少个条目时开始预加载下一页。 */
private const val LOAD_MORE_THRESHOLD = 10

/** 索引页筛选行标题的宽度，保证各行芯片起始位置对齐。 */
private val FilterTitleWidth = 52.dp

/** 索引页卡片缩放：与影视分区信息流保持一致。 */
private const val CARD_SCALE = 0.8f

/**
 * PGC 索引页路由注册。
 *
 * 分区与预设筛选由 [PgcIndexViewModel] 从 [PgcIndexRoute] 读取。
 */
fun NavGraphBuilder.pgcIndexScreen(navController: NavController) {
    composable<PgcIndexRoute> {
        PgcIndexScreen(navController = navController)
    }
}

/**
 * 分区索引页。
 *
 * 版面自上而下：标题（「电影索引」）→ 依次排列的筛选行 → 信息流网格。
 * 筛选行与信息流在同一个懒网格里，向下浏览信息流时筛选区会自然滚出屏幕，
 * 避免固定筛选区占掉半个电视屏幕。
 */
@Composable
private fun PgcIndexScreen(navController: NavController) {
    val viewModel: PgcIndexViewModel = hiltViewModel()
    val filters by viewModel.filters.collectAsStateWithLifecycle()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val type = viewModel.pgcType

    val focusSaver = rememberFocusSaver()
    focusSaver.RestoreFocus()
    val gridState = rememberLazyGridState()

    val filterRows = remember(type, filters) { buildIndexFilterRows(type, filters) }

    // 进入页面（非从详情页返回）时把焦点送到第一个筛选项：筛选是这一页的主操作，
    // 且顶部没有其它可聚焦入口。首帧懒网格的子项还没挂上，需要短暂重试。
    val entryRequester = focusSaver.focusRequesterFor(INDEX_ENTRY_FOCUS_KEY)
    LaunchedEffect(Unit) {
        if (focusSaver.savedKeyValue().isNotEmpty()) return@LaunchedEffect
        repeat(8) {
            if (runCatching { entryRequester.requestFocus() }.isSuccess) return@LaunchedEffect
            delay(80L)
        }
    }

    // 切换筛选后回到顶部：结果从第一条开始看，筛选条件也保持可见。
    //
    // 必须用「签名比对」而不是直接 LaunchedEffect(filters)：从详情页返回时本页会重新
    // 进入 composition，LaunchedEffect 会再跑一次，直接滚顶就丢了用户原来的浏览位置
    // （懒网格自己会恢复滚动位置，这里一滚就白恢复了）。
    // 签名用 rememberSaveable 保存，跨导航同样保留。
    val filterSignature = filters.toString()
    var scrolledSignature by rememberSaveable { mutableStateOf(filterSignature) }
    LaunchedEffect(filterSignature) {
        if (scrolledSignature != filterSignature) {
            scrolledSignature = filterSignature
            gridState.scrollToItem(0)
        }
    }

    LaunchedEffect(gridState) {
        snapshotFlow {
            val info = gridState.layoutInfo
            info.visibleItemsInfo.lastOrNull()?.index to info.totalItemsCount
        }.distinctUntilChanged()
            .filter { (lastVisible, total) ->
                lastVisible != null && total > 0 && lastVisible >= total - LOAD_MORE_THRESHOLD
            }.collect { viewModel.loadMore() }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TvLazyVerticalGrid(
            modifier = Modifier.fillMaxSize(),
            state = gridState,
            columns = GridCells.Fixed(5),
            // 顶部留出状态栏高度：本页是独立路由，没有 Scaffold 帮忙避让系统栏
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 40.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "title") {
                Text(
                    // 与下方信息流卡片左边缘对齐，不再额外缩进
                    modifier = Modifier.padding(bottom = 4.dp),
                    text = "${pgcTypeName(type)}索引",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            // 筛选行必须通栏：它是「标题 + 一整排芯片」，按单列排版会被挤成一格宽
            items(filterRows, span = { GridItemSpan(maxLineSpan) }, key = { "filter_${it.key}" }) { row ->
                PgcIndexFilterRowItem(
                    row = row,
                    focusSaver = focusSaver,
                    entryKey = if (row == filterRows.first()) INDEX_ENTRY_FOCUS_KEY else null,
                    onSelect = viewModel::selectOption,
                )
            }

            itemsIndexed(
                items = state.items,
                key = { index, _ -> "item_$index" },
            ) { index, item ->
                PgcIndexItemCard(
                    item = item,
                    index = index,
                    focusSaver = focusSaver,
                    onClick = { navigateToPgcItem(navController, item) },
                )
            }

            item(span = { GridItemSpan(maxLineSpan) }, key = "footer") {
                when {
                    state.error && state.items.isEmpty() ->
                        PgcIndexRetry(onRetry = { viewModel.loadFirstPage() }, focusSaver = focusSaver)

                    // 该筛选组合下没有条目：明确告知，避免用户误以为是加载问题
                    state.items.isEmpty() && !state.loading ->
                        Text(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 24.dp),
                            text = "没有找到相关内容",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )

                    else ->
                        ListFooterTip(
                            isLoading = state.loading,
                            isError = state.error,
                            hasMore = state.hasMore,
                            itemsIsEmpty = state.items.isEmpty(),
                        )
                }
            }
        }
    }
}

/**
 * 一行筛选项：行标题 + 可横向滚动的芯片。
 *
 * @param row 行数据（含选中态）。
 * @param focusSaver 焦点恢复器。
 * @param entryKey 非空时该行首个芯片占用「页面进入焦点」的 key。
 * @param onSelect 点击筛选项回调：(参数 key, 枚举名)。
 */
@Composable
private fun PgcIndexFilterRowItem(
    row: PgcIndexFilterRow,
    focusSaver: FocusSaver,
    entryKey: String?,
    onSelect: (String, String) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            modifier = Modifier.width(FilterTitleWidth),
            text = "${row.title}：",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        LazyRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            lazyRowItemsIndexed(
                items = row.options,
                key = { _, option -> option.value },
            ) { index, option ->
                PgcIndexChip(
                    text = option.label,
                    selected = option.selected,
                    onClick = { onSelect(row.key, option.value) },
                    modifier =
                        Modifier.focusSaverItem(
                            focusSaver,
                            if (entryKey != null && index == 0) {
                                entryKey
                            } else {
                                "filter_${row.key}_${option.value}"
                            },
                        ),
                )
            }
        }
    }
}

/**
 * 索引结果卡片。
 *
 * @param item 条目数据。
 * @param index 在列表中的位置，用于焦点记忆 key。
 * @param focusSaver 焦点恢复器。
 * @param onClick 点击回调。
 */
@Composable
private fun PgcIndexItemCard(
    item: PgcItem,
    index: Int,
    focusSaver: FocusSaver,
    onClick: () -> Unit,
) {
    val cardData =
        remember(item) {
            SeasonCardData(
                seasonId = item.seasonId,
                title = item.title,
                subTitle = item.subTitle,
                cover = item.cover,
                rating = item.rating,
            )
        }
    SeasonCard(
        data = cardData,
        onClick = onClick,
        onGoToDetailPage = onClick,
        scale = CARD_SCALE,
        modifier = Modifier.focusSaverItem(focusSaver, "pgc_index_item_$index"),
    )
}

/**
 * 首屏加载失败时的重试入口。
 *
 * @param onRetry 重试回调。
 * @param focusSaver 焦点恢复器。
 */
@Composable
private fun PgcIndexRetry(
    onRetry: () -> Unit,
    focusSaver: FocusSaver,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "加载失败",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        PgcIndexChip(
            text = "重试",
            onClick = onRetry,
            modifier = Modifier.focusSaverItem(focusSaver, "pgc_index_retry"),
        )
    }
}
