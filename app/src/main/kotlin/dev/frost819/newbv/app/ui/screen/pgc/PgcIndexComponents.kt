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
) {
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
            val isLastRow = rowIndex == rows.lastIndex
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
                    modifier =
                        Modifier
                            .weight(1f)
                            .then(
                                if (isLastRow && onNavigateDown != null) {
                                    // 最后一行按下直接进信息流：行内芯片与首行卡片之间隔着
                                    // 多行筛选，交给空间搜索容易落在空处。
                                    Modifier.onPreviewKeyEvent { event ->
                                        if (event.key == Key.DirectionDown &&
                                            event.type == KeyEventType.KeyDown
                                        ) {
                                            onNavigateDown()
                                        } else {
                                            false
                                        }
                                    }
                                } else {
                                    Modifier
                                },
                            ),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item(key = "all_${row.key}") {
                        PgcIndexChip(
                            text = "全部",
                            onClick = onAllClick,
                            modifier =
                                Modifier.focusSaverItem(
                                    focusSaver,
                                    if (rowIndex == 0) entryKey else "quick_${row.key}_all",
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
                                Modifier.focusSaverItem(
                                    focusSaver,
                                    "quick_${row.key}_$index",
                                ),
                        )
                    }
                }
            }
        }
    }
}
