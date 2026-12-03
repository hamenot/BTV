package dev.frost819.newbv.app.viewmodel.pgc

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.frost819.newbv.app.ui.navigation.PgcIndexRoute
import dev.frost819.newbv.app.ui.screen.pgc.PgcIndexFilters
import dev.frost819.newbv.app.ui.screen.pgc.defaultPgcIndexFilters
import dev.frost819.newbv.biliapi.entity.pgc.PgcItem
import dev.frost819.newbv.biliapi.entity.pgc.PgcType
import dev.frost819.newbv.biliapi.entity.pgc.index.IndexOrderType
import dev.frost819.newbv.biliapi.entity.pgc.index.PgcIndexData
import dev.frost819.newbv.biliapi.repositories.PgcRepository
import dev.frost819.newbv.core.log.Loggers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import javax.inject.Inject

/** 单页拉取的超时时间（毫秒）。 */
private const val LOAD_TIMEOUT_MS = 10_000L

/** 索引页每页条目数，5 列 × 4 行。 */
private const val PAGE_SIZE = 20

/**
 * PGC 索引页 UI 状态。
 *
 * @property items 当前筛选条件下已加载的条目。
 * @property loading 是否正在加载（首屏或下一页）。
 * @property error 本次加载是否失败。
 * @property hasMore 是否还有下一页。
 * @property total 当前筛选条件下的条目总数（由接口下发）。
 */
@Immutable
data class PgcIndexUiState(
    val items: List<PgcItem> = emptyList(),
    val loading: Boolean = false,
    val error: Boolean = false,
    val hasMore: Boolean = true,
    val total: Int = 0,
)

/**
 * PGC 索引页 ViewModel。
 *
 * 管理某个分区的筛选条件与分页数据：切换任一筛选项都会清空列表并回到第 1 页，
 * 触底时按接口下发的 `has_next` 继续翻页。
 *
 * 分区与预设筛选从 [PgcIndexRoute] 读取（快捷索引点击时带过来），
 * 因此同一分区可以打开多个不同预设的索引页实例。
 *
 * @param pgcRepository PGC 数据仓库。
 * @param savedStateHandle Navigation 参数。
 */
@HiltViewModel
class PgcIndexViewModel
    @Inject
    constructor(
        private val pgcRepository: PgcRepository,
        savedStateHandle: SavedStateHandle,
    ) : ViewModel() {
        private val route = savedStateHandle.toRoute<PgcIndexRoute>()

        /** 当前分区。路由里是枚举名，解析失败时退回电影，避免整页不可用。 */
        val pgcType: PgcType =
            runCatching { PgcType.valueOf(route.pgcType) }.getOrDefault(PgcType.Movie)

        private val logger = Loggers.get("PgcIndexViewModel")

        private val _filters =
            MutableStateFlow(
                defaultPgcIndexFilters(pgcType).let { defaults ->
                    // 快捷索引带过来的预设（热播/风格/地区…）
                    if (route.filterKey.isBlank() || route.filterValue.isBlank()) {
                        defaults
                    } else {
                        defaults.apply(route.filterKey, route.filterValue)
                    }
                },
            )

        /** 当前筛选条件。UI 据此高亮各行的选中项，无预设时即为分区默认值。 */
        val filters: StateFlow<PgcIndexFilters> = _filters.asStateFlow()

        private val _uiState = MutableStateFlow(PgcIndexUiState())
        val uiState: StateFlow<PgcIndexUiState> = _uiState.asStateFlow()

        /** 下一次要请求的页；接口的 `num` 从 1 开始。 */
        private var page = PgcIndexData.PgcIndexPage(pageSize = PAGE_SIZE)

        /** 当前拉取任务。切换筛选时取消上一次未完成的请求，避免结果串台。 */
        private var loadJob: Job? = null

        init {
            loadFirstPage()
        }

        /**
         * 修改某个筛选项并重新加载。
         *
         * 值没有变化时直接返回：避免用户重复点击同一项导致的无谓刷新。
         *
         * @param key 参数 key，见 `PgcIndexFilterKey`。
         * @param value 枚举常量名。
         */
        fun selectOption(
            key: String,
            value: String,
        ) {
            val next = _filters.value.apply(key, value)
            if (next == _filters.value) return
            _filters.value = next
            loadFirstPage()
        }

        /** 回到第 1 页重新加载（筛选变化、错误重试都走这里）。 */
        fun loadFirstPage() {
            loadJob?.cancel()
            page = PgcIndexData.PgcIndexPage(pageSize = PAGE_SIZE)
            _uiState.value = PgcIndexUiState(loading = true)
            loadJob = viewModelScope.launch { requestPage() }
        }

        /** 加载下一页。正在加载或已无更多时忽略。 */
        fun loadMore() {
            val current = _uiState.value
            if (current.loading || !current.hasMore) return
            loadJob = viewModelScope.launch { requestPage() }
        }

        /**
         * 按当前筛选条件请求 [page]。
         *
         * 成功时把新条目追加到列表尾部并把游标推进到下一页；
         * 失败时只标记 error，已加载的内容保持可见。
         */
        private suspend fun requestPage() {
            _uiState.update { it.copy(loading = true, error = false) }

            runCatching {
                withTimeout(LOAD_TIMEOUT_MS) {
                    val filters = _filters.value
                    pgcRepository.getPgcIndex(
                        pgcType = pgcType,
                        indexOrder = filters.order,
                        // 列表页固定降序：与网页版索引默认一致
                        indexOrderType = IndexOrderType.Desc,
                        seasonVersion = filters.seasonVersion,
                        spokenLanguage = filters.spokenLanguage,
                        area = filters.area,
                        isFinish = filters.isFinish,
                        copyright = filters.copyright,
                        seasonStatus = filters.seasonStatus,
                        seasonMonth = filters.seasonMonth,
                        producer = filters.producer,
                        year = filters.year,
                        releaseDate = filters.releaseDate,
                        style = filters.style,
                        page = page,
                    )
                }
            }.onSuccess { data ->
                page = data.nextPage
                logger.info {
                    "PGC index ok: type=$pgcType page=${page.currentPage} items=${data.list.size} hasNext=${page.hasNext}"
                }
                _uiState.update {
                    it.copy(
                        items = it.items + data.list,
                        hasMore = page.hasNext,
                        total = page.totalSize,
                        loading = false,
                        error = false,
                    )
                }
            }.onFailure { error ->
                if (error is CancellationException && error !is TimeoutCancellationException) {
                    throw error
                }
                logger.warn(error) { "Failed to load PGC index: type=$pgcType page=${page.nextPage}" }
                _uiState.update { it.copy(loading = false, error = true) }
            }
        }
    }
