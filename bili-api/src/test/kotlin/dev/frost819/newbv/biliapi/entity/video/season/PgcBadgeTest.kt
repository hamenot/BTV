package dev.frost819.newbv.biliapi.entity.video.season

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * [PgcBadge] 构造与整季角标挑选逻辑的单元测试。
 */
class PgcBadgeTest {
    @Test
    fun `from returns null when text is blank`() {
        assertThat(PgcBadge.from(text = "", bgColor = "#FB7299", bgColorNight = null)).isNull()
        assertThat(PgcBadge.from(text = "  ", bgColor = null, bgColorNight = null)).isNull()
    }

    @Test
    fun `from keeps server colors`() {
        val badge = PgcBadge.from(text = "付费", bgColor = "#FAAB4B", bgColorNight = "#BA833F")!!

        assertThat(badge.text).isEqualTo("付费")
        assertThat(badge.bgColor).isEqualTo("#FAAB4B")
        assertThat(badge.bgColorNight).isEqualTo("#BA833F")
    }

    @Test
    fun `from falls back to official colors when server omits them`() {
        val vip = PgcBadge.from(text = "会员", bgColor = null, bgColorNight = null)!!
        val paid = PgcBadge.from(text = "付费", bgColor = "", bgColorNight = null)!!

        assertThat(vip.bgColor).isEqualTo(PgcBadge.VIP_COLOR)
        assertThat(vip.bgColorNight).isEqualTo(PgcBadge.VIP_COLOR)
        assertThat(paid.bgColor).isEqualTo(PgcBadge.PAY_COLOR)
    }

    @Test
    fun `pickSeasonBadge prefers vip over paid`() {
        val paid = PgcBadge.from("付费", null, null)
        val vip = PgcBadge.from("会员", null, null)

        assertThat(PgcBadge.pickSeasonBadge(listOf(null, paid, vip))).isEqualTo(vip)
    }

    @Test
    fun `pickSeasonBadge returns first badge when no vip`() {
        val paid = PgcBadge.from("付费", null, null)
        val limited = PgcBadge.from("限免", null, null)

        assertThat(PgcBadge.pickSeasonBadge(listOf(null, paid, limited))).isEqualTo(paid)
    }

    @Test
    fun `pickSeasonBadge returns null when no badge`() {
        assertThat(PgcBadge.pickSeasonBadge(listOf(null, null))).isNull()
        assertThat(PgcBadge.pickSeasonBadge(emptyList())).isNull()
    }
}
