package dev.frost819.newbv.biliapi.entity.video.season

/**
 * PGC 角标（会员 / 付费 / 独家 / 限免 等）。
 *
 * 文案与配色都取服务端 `badge` + `badge_info`，与网页/客户端完全一致：
 * 会员 `#FB7299`、付费 `#FAAB4B`、独家 `#00C0FF`。
 * 不在这里做"哪种颜色代表什么"的推断——官方换配色时不用改代码。
 *
 * @param text 角标文案，例如"会员"、"付费"
 * @param bgColor 日间背景色（`#RRGGBB`）
 * @param bgColorNight 夜间背景色（`#RRGGBB`），为空时回退 [bgColor]
 */
data class PgcBadge(
    val text: String,
    val bgColor: String,
    val bgColorNight: String = bgColor,
) {
    companion object {
        /** 会员角标官方配色，服务端缺配色时兜底。 */
        const val VIP_COLOR = "#FB7299"

        /** 付费角标官方配色，服务端缺配色时兜底。 */
        const val PAY_COLOR = "#FAAB4B"

        /** 会员文案，用于在多集里挑"整季最该显示的角标"。 */
        private val vipTexts = setOf("会员", "大会员")

        /**
         * 由服务端文案与配色构造，文案为空时返回 null（无角标）。
         *
         * @param text 角标文案
         * @param bgColor 日间背景色，可空
         * @param bgColorNight 夜间背景色，可空
         */
        fun from(
            text: String,
            bgColor: String?,
            bgColorNight: String?,
        ): PgcBadge? {
            if (text.isBlank()) return null
            val fallback = if (text in vipTexts) VIP_COLOR else PAY_COLOR
            val day = bgColor?.takeIf { it.isNotBlank() } ?: fallback
            return PgcBadge(
                text = text,
                bgColor = day,
                bgColorNight = bgColorNight?.takeIf { it.isNotBlank() } ?: day,
            )
        }

        /**
         * 从整季分集里挑一个代表整季的角标。
         *
         * 网页季详情没有季级角标字段，只有分集角标；一季里"会员"比"付费"更该被突出
         * （买了会员就能看全集，付费只是单集），所以会员优先。
         *
         * @param badges 分集角标
         */
        fun pickSeasonBadge(badges: List<PgcBadge?>): PgcBadge? =
            badges.filterNotNull().firstOrNull { it.text in vipTexts }
                ?: badges.filterNotNull().firstOrNull()
    }
}
