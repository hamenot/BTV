package dev.frost819.newbv.app.ui.component.player

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.util.Calendar

/**
 * 播放界面右上角的常显时间（设置项「常显时间」）。
 *
 * 与控制条解耦：控制条收起后依然显示——「常显」就是随时能看时间，不必先唤出控制条。
 * 点播与直播共用：位置对齐两侧顶栏的时钟，开启后顶栏隐藏自己的时钟，切换时不跳动、
 * 也不会出现同一个时间画两遍（见 `ControllerVideoInfo` / `LiveControllerInfo` 的
 * `showClock` 参数）。
 *
 * 调用方负责传时间值：点播取 `uiState.clock`（`PlayerViewModel` 每秒刷新），
 * 直播取 [rememberMinuteClock]。两处都从系统时间取整分，值一致。
 *
 * @param clock 当前时间（hour, minute）。
 */
@Composable
fun BoxScope.PlayerClockOverlay(clock: Pair<Int, Int>) {
    Text(
        modifier =
            Modifier
                .align(Alignment.TopEnd)
                .padding(
                    top = PlayerControlsDefaults.TitleTopPadding,
                    end = PlayerControlsDefaults.HorizontalPadding,
                ),
        text = "${clock.first.toTwoDigits()}:${clock.second.toTwoDigits()}",
        style = MaterialTheme.typography.titleMedium,
        color = PlayerControlsDefaults.SecondaryContent,
    )
}

/**
 * 分钟级时钟：对齐到下一个整分才刷新一次。
 *
 * 直播播放器没有 ViewModel 级的时钟源（原来的 `getClock()` 只在重组时读一次，
 * 顶栏时钟会停在页面首次组合的时刻），这里给出一个自走的共享值，顶栏与常显时钟共用。
 * 时间只精确到分钟，所以按整分刷新即可，不必每秒重组。
 *
 * @return 当前时间（hour, minute）。
 */
@Composable
fun rememberMinuteClock(): Pair<Int, Int> {
    var clock by remember { mutableStateOf(currentHourMinute()) }
    LaunchedEffect(Unit) {
        while (isActive) {
            // +20ms 余量：跨分瞬间读到的仍是上一分钟时，下一轮会立刻补上
            delay(60_000L - System.currentTimeMillis() % 60_000L + 20L)
            clock = currentHourMinute()
        }
    }
    return clock
}

/** 读取系统时间的小时与分钟。 */
private fun currentHourMinute(): Pair<Int, Int> {
    val calendar = Calendar.getInstance()
    return calendar.get(Calendar.HOUR_OF_DAY) to calendar.get(Calendar.MINUTE)
}

/** 两位补零：`9` → `09`。 */
private fun Int.toTwoDigits(): String = if (this < 10) "0$this" else toString()
