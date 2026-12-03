package dev.frost819.newbv.app.ui.component

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import dev.frost819.newbv.biliapi.entity.video.season.PgcBadge

/**
 * PGC 封面角标（会员 / 付费 / 独家 / 限免）。
 *
 * 版式对齐官方：右上角小圆角矩形、纯色底、白色小字。
 * 配色直接取服务端 `badge_info.bg_color`，官方调整配色时无需改代码；
 * 解析失败才退回 [PgcBadge.VIP_COLOR]。
 *
 * @param badge 角标数据
 * @param modifier 修饰符，调用方负责对齐与边距
 */
@Composable
fun PgcBadgeChip(
    badge: PgcBadge,
    modifier: Modifier = Modifier,
) {
    val containerColor = remember(badge.bgColor) { badge.bgColor.toComposeColor() }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(4.dp),
        colors = SurfaceDefaults.colors(containerColor = containerColor, contentColor = Color.White),
    ) {
        Text(
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
            text = badge.text,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

/**
 * `#RRGGBB` / `#AARRGGBB` 转 Compose 颜色，非法值退回会员角标配色。
 *
 * 服务端配色是固定格式的十六进制串；这里用 `runCatching` 兜住脏数据，
 * 避免一条脏角标把整个详情页炸掉。
 */
private fun String.toComposeColor(): Color =
    runCatching { Color(android.graphics.Color.parseColor(this)) }
        .getOrDefault(Color(android.graphics.Color.parseColor(PgcBadge.VIP_COLOR)))
