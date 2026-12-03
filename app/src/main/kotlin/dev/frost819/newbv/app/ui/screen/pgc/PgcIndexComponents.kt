package dev.frost819.newbv.app.ui.screen.pgc

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import dev.frost819.newbv.app.ui.component.FocusSaver
import dev.frost819.newbv.app.ui.component.focusSaverItem
import dev.frost819.newbv.core.focus.focusInvertedColors
import dev.frost819.newbv.core.focus.touchClickable

/** 筛选芯片的统一高度，与分集页的芯片保持同一视觉规格。 */
private val ChipHeight = 36.dp

/** 快捷索引行标题的宽度，保证各行的芯片起始位置对齐。 */
private val QuickIndexTitleWidth = 52.dp

/**
 * 方向键接管：在 [key] 按下（KeyDown）时调用 [handler]，返回 true 表示事件已消费。
 *
 * 用于「必须显式指定落点」的场景——轨道覆盖在内容左侧、快捷索引三行各自在自己的
 * 懒行里，交给焦点系统的空间搜索会按几何距离就近挑目标，落点全看元素当时的坐标
 * （实测快捷索引行首按左会落到「搜索」，其停留自动进入还会把整页切走）。
 *
 * @param key 要接管的按键。
 * @param handler 焦点走向；返回 false 表示目标未就绪，回退焦点系统的默认搜索。
 */
internal fun Modifier.onDpadKeyDown(
    key: Key,
    handler: (() -> Boolean)?,
): Modifier =
    if (handler == null) {
        this
    } else {
        this.onPreviewKeyEvent { event ->
            if (event.key == key && event.type == KeyEventType.KeyDown) {
                handler()
            } else {
                false
            }
        }
    }

/**
 * 快捷索引芯片在 [FocusSaver] 中登记的焦点 key。
 *
 * 行首「全部」与其余选项分开命名，避免选项下标与之混淆；上行/下行按位置定位芯片时
 * 必须走同一个函数，否则取到的 [FocusRequester] 跟实际登记的 key 对不上。
 *
 * @param rowKey 行的 key（由 `buildQuickIndexRows` 下发）。
 * @param position 芯片在行内的位置，0 表示行首的「全部」。
 */
private fun quickChipFocusKey(
    rowKey: String,
    position: Int,
): String = if (position == 0) "quick_${rowKey}_all" else "quick_${rowKey}_opt_${position - 1}"

/**
 * 索引筛选项芯片。
 *
 * 视觉与项目内其它「可选标签」（如分集页的系列芯片）一致：surfaceVariant 底、
 * 聚焦整体反色、不做聚焦放大（放大后相邻芯片会重叠）。选中项用 secondaryContainer
 * 加描边区分，避免与「聚焦反色」这一层反馈混淆。
 *
 * @param text 文案。
 * @param selected 是否为当前选中项。
 * @param onClick 点击回调。
 * @param modifier Modifier。
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun PgcIndexChip(
    text: String,
    selected: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = MaterialTheme.shapes.small
    Surface(
        modifier =
            modifier
                .clip(shape)
                .then(
                    if (selected) {
                        Modifier.border(2.dp, MaterialTheme.colorScheme.border, shape)
                    } else {
                        Modifier
                    },
                ).touchClickable(onClick = onClick),
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(shape = shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        colors =
            focusInvertedColors(
                containerColor =
                    if (selected) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                contentColor =
                    if (selected) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
            ),
    ) {
        Box(
            modifier =
                Modifier
                    .height(ChipHeight)
                    .widthIn(min = 56.dp)
                    .padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
            )
        }
    }
}

/**
 * 横幅下方的快捷索引。
 *
 * 版式对齐 B 站网页版分区页的索引模块：左侧是行标题（热播 / 风格 / 地区），
 * 右侧是一排可横向滚动的入口，首个固定为「全部」——点它进入未过滤的索引页，
 * 点其它项则以该项为预设进入索引页。
 *
 * 这里只做跳转，不承载过滤状态，因此不显示选中态。
 *
 * @param rows 快捷索引行（见 [buildQuickIndexRows]）。
 * @param focusSaver 焦点恢复器。
 * @param entryKey 第一行首个芯片在 [focusSaver] 中登记的 key，供横幅按下时定位。
 * @param onOptionClick 点击具体入口：(参数 key, 枚举名)。
 * @param onAllClick 点击「全部」：跳转未预设的索引页。
 * @param modifier Modifier。
 * @param onNavigateDown 最后一行按下方向键的去向（聚焦信息流首卡），null 表示走默认空间搜索。
 * @param onNavigateLeft 每行首个入口（「全部」，即行内最左位置）按左键的去向
 *   （聚焦拥有本页顶栏的轨道条目），null 表示走默认空间搜索。
 *   必须显式指定：轨道是覆盖在左侧的兄弟节点，空间搜索按纵向距离就近挑条目，
 *   落点取决于芯片当时的纵向位置——实测会落到「搜索」，其停留自动进入还会把
 *   整页切走。与顶栏最左 Tab 的左移保持同一套规则。
 */
@Composable
fun PgcQuickIndex(
    rows: List<PgcQuickIndexRow>,
    focusSaver: FocusSaver,
    entryKey: String,
    onOptionClick: (String, String) -> Unit,
    onAllClick: () -> Unit,
    modifier: Modifier = Modifier,
    onNavigateDown: (() -> Boolean)? = null,
    onNavigateLeft: (() -> Boolean)? = null,
) {
    // 下行落点：同一列的下一行芯片（下一行没有该位置时退到它的末项）。
    //
    // 必须显式接管：三行芯片各自在自己的 LazyRow 里，交给焦点系统的二维搜索会
    // 越过中间的行直接落到信息流首卡——实测「热播·全部」按下 → 跳过风格/地区，
    // 而向上（从信息流回末行）却是正常的，方向之间完全不对称。
    fun downTarget(
        rowIndex: Int,
        position: Int,
    ): (() -> Boolean)? {
        val nextRow = rows.getOrNull(rowIndex + 1) ?: return onNavigateDown
        return {
            val targetPosition = position.coerceAtMost(nextRow.options.size)
            runCatching {
                focusSaver
                    .focusRequesterFor(quickChipFocusKey(nextRow.key, targetPosition))
                    .requestFocus()
            }.isSuccess
        }
    }

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                // 左右不再额外留白：本栏要和上方横幅（封面）左右边缘严格对齐，
                // 缩进由外层栅格统一提供。
                .padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        rows.forEachIndexed { rowIndex, row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    modifier = Modifier.width(QuickIndexTitleWidth),
                    text = row.title,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                LazyRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item(key = "all_${row.key}") {
                        PgcIndexChip(
                            text = "全部",
                            onClick = onAllClick,
                            modifier =
                                Modifier
                                    .onDpadKeyDown(Key.DirectionDown, downTarget(rowIndex, 0))
                                    // 行内首个芯片就是本行的最左边界：按左应离开内容区
                                    // 去轨道，而不是交给空间搜索按纵向距离乱挑。
                                    .onDpadKeyDown(Key.DirectionLeft, onNavigateLeft)
                                    .focusSaverItem(
                                        focusSaver,
                                        if (rowIndex == 0) entryKey else quickChipFocusKey(row.key, 0),
                                    ),
                        )
                    }
                    itemsIndexed(
                        items = row.options,
                        key = { _, option -> option.value },
                    ) { index, option ->
                        PgcIndexChip(
                            text = option.label,
                            onClick = { onOptionClick(row.key, option.value) },
                            modifier =
                                Modifier
                                    .onDpadKeyDown(Key.DirectionDown, downTarget(rowIndex, index + 1))
                                    .focusSaverItem(
                                        focusSaver,
                                        quickChipFocusKey(row.key, index + 1),
                                    ),
                        )
                    }
                }
            }
        }
    }
}
