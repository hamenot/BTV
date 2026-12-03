package dev.frost819.newbv.app.ui.screen.pgc

import androidx.compose.runtime.Immutable
import dev.frost819.newbv.biliapi.entity.pgc.PgcType
import dev.frost819.newbv.biliapi.entity.pgc.index.Area
import dev.frost819.newbv.biliapi.entity.pgc.index.Copyright
import dev.frost819.newbv.biliapi.entity.pgc.index.IndexOrder
import dev.frost819.newbv.biliapi.entity.pgc.index.IsFinish
import dev.frost819.newbv.biliapi.entity.pgc.index.Producer
import dev.frost819.newbv.biliapi.entity.pgc.index.ReleaseDate
import dev.frost819.newbv.biliapi.entity.pgc.index.SeasonMonth
import dev.frost819.newbv.biliapi.entity.pgc.index.SeasonStatus
import dev.frost819.newbv.biliapi.entity.pgc.index.SeasonVersion
import dev.frost819.newbv.biliapi.entity.pgc.index.SpokenLanguage
import dev.frost819.newbv.biliapi.entity.pgc.index.Style
import dev.frost819.newbv.biliapi.entity.pgc.index.Year

/**
 * 索引页筛选条件的统一 key。
 *
 * 路由预设与 UI → ViewModel 的交互都通过这套字符串 key 传递，
 * 避免在每层重复展开「哪个枚举对应哪个参数」的分支。
 */
object PgcIndexFilterKey {
    const val Area = "area"
    const val Style = "style"
    const val Year = "year"
    const val ReleaseDate = "release_date"
    const val SeasonStatus = "season_status"
    const val SeasonVersion = "season_version"
    const val SpokenLanguage = "spoken_language"
    const val IsFinish = "is_finish"
    const val Copyright = "copyright"
    const val SeasonMonth = "season_month"
    const val Producer = "producer"
    const val Order = "order"
}

/**
 * 索引页当前的全部筛选条件。
 *
 * 各分区的官方索引参数并不统一（电影用「上映时间」、番剧用「年份」，
 * 纪录片有「出品」而综艺只有「风格 + 付费」），这里把参数全集放在一个
 * 不可变对象里，实际请求时由 [dev.frost819.newbv.biliapi.repositories.PgcRepository.getPgcIndex]
 * 按分区挑选需要的字段。
 *
 * @property area 地区。
 * @property style 风格。
 * @property year 年份（番剧/国创）。
 * @property releaseDate 上映时间（电影/电视剧/纪录片）。
 * @property seasonStatus 付费状态。
 * @property seasonVersion 类型（正片/电影/其他）。
 * @property spokenLanguage 配音。
 * @property isFinish 完结状态。
 * @property copyright 版权。
 * @property seasonMonth 季度。
 * @property producer 出品方。
 * @property order 排序方式。
 */
@Immutable
data class PgcIndexFilters(
    val area: Area = Area.All,
    val style: Style = Style.All,
    val year: Year = Year.All,
    val releaseDate: ReleaseDate = ReleaseDate.All,
    val seasonStatus: SeasonStatus = SeasonStatus.All,
    val seasonVersion: SeasonVersion = SeasonVersion.All,
    val spokenLanguage: SpokenLanguage = SpokenLanguage.All,
    val isFinish: IsFinish = IsFinish.All,
    val copyright: Copyright = Copyright.All,
    val seasonMonth: SeasonMonth = SeasonMonth.All,
    val producer: Producer = Producer.All,
    val order: IndexOrder = IndexOrder.UpdateTime,
) {
    /**
     * 按 key/value 派生出新的筛选条件。
     *
     * value 是枚举常量名（与路由参数一致）。无法解析时原样返回，
     * 这样即使外部传了过期的枚举名，也只是该行退回默认值而不会崩。
     */
    fun apply(
        key: String,
        value: String,
    ): PgcIndexFilters =
        when (key) {
            PgcIndexFilterKey.Area -> orSelf { copy(area = Area.valueOf(value)) }
            PgcIndexFilterKey.Style -> orSelf { copy(style = Style.valueOf(value)) }
            PgcIndexFilterKey.Year -> orSelf { copy(year = Year.valueOf(value)) }
            PgcIndexFilterKey.ReleaseDate -> orSelf { copy(releaseDate = ReleaseDate.valueOf(value)) }
            PgcIndexFilterKey.SeasonStatus -> orSelf { copy(seasonStatus = SeasonStatus.valueOf(value)) }
            PgcIndexFilterKey.SeasonVersion -> orSelf { copy(seasonVersion = SeasonVersion.valueOf(value)) }
            PgcIndexFilterKey.SpokenLanguage -> orSelf { copy(spokenLanguage = SpokenLanguage.valueOf(value)) }
            PgcIndexFilterKey.IsFinish -> orSelf { copy(isFinish = IsFinish.valueOf(value)) }
            PgcIndexFilterKey.Copyright -> orSelf { copy(copyright = Copyright.valueOf(value)) }
            PgcIndexFilterKey.SeasonMonth -> orSelf { copy(seasonMonth = SeasonMonth.valueOf(value)) }
            PgcIndexFilterKey.Producer -> orSelf { copy(producer = Producer.valueOf(value)) }
            PgcIndexFilterKey.Order -> orSelf { copy(order = IndexOrder.valueOf(value)) }
            else -> this
        }

    /** 执行可能抛 [IllegalArgumentException] 的转换，失败时保留原值。 */
    private inline fun orSelf(block: () -> PgcIndexFilters): PgcIndexFilters = runCatching(block).getOrDefault(this)
}

/**
 * 索引页一行筛选条件。
 *
 * @property key 该行对应的参数 key（见 [PgcIndexFilterKey]）。
 * @property title 行标题（如「地区」「风格」）。
 * @property options 行内全部选项，含「全部」。
 */
@Immutable
data class PgcIndexFilterRow(
    val key: String,
    val title: String,
    val options: List<PgcIndexFilterOption>,
)

/**
 * 单个筛选项。
 *
 * @property value 枚举常量名，选中时回传给 ViewModel。
 * @property label 显示文案，与 B 站网页版索引一致。
 * @property selected 当前是否命中。
 */
@Immutable
data class PgcIndexFilterOption(
    val value: String,
    val label: String,
    val selected: Boolean,
)

/**
 * 快捷索引的一行（横幅下方）。
 *
 * @property key 点击后跳到索引页时预设的参数 key。
 * @property title 行标题，与网页版分区页的索引模块一致（热播/风格/地区…）。
 * @property options 行内选项，不含「全部」——「全部」由 UI 统一补在最前面。
 */
@Immutable
data class PgcQuickIndexRow(
    val key: String,
    val title: String,
    val options: List<PgcQuickIndexOption>,
)

/**
 * 快捷索引的单个选项。
 *
 * @property value 枚举常量名，作为索引页的预设值。
 * @property label 显示文案。
 */
@Immutable
data class PgcQuickIndexOption(
    val value: String,
    val label: String,
)

/** 快捷索引每行最多展示的选项数，与网页版索引模块的两列五行对齐。 */
private const val QUICK_INDEX_MAX_OPTIONS = 10

/**
 * 分区显示名。
 *
 * @param type PGC 分区。
 */
fun pgcTypeName(type: PgcType): String =
    when (type) {
        PgcType.Anime -> "番剧"
        PgcType.GuoChuang -> "国创"
        PgcType.Movie -> "电影"
        PgcType.Documentary -> "纪录片"
        PgcType.Tv -> "电视剧"
        PgcType.Variety -> "综艺"
    }

/**
 * 分区的默认筛选条件。
 *
 * 排序取该分区官方索引的第一项（电影/电视剧为播放数量、番剧为追番人数），
 * 与索引页排序行里默认高亮的项保持一致。
 */
fun defaultPgcIndexFilters(type: PgcType): PgcIndexFilters {
    val orders = IndexOrder.getList(type)
    return PgcIndexFilters(order = orders.firstOrNull() ?: IndexOrder.UpdateTime)
}

/**
 * 构建索引页顶部的全部筛选行。
 *
 * 行内顺序与网页版索引一致：先地区/风格/年份，再分区专属项（类型/配音/出品），
 * 然后是付费与状态类条件，排序固定放最后一行。
 *
 * @param type 分区。
 * @param filters 当前筛选条件，用于标记选中项。
 */
fun buildIndexFilterRows(
    type: PgcType,
    filters: PgcIndexFilters,
): List<PgcIndexFilterRow> {
    val rows = mutableListOf<PgcIndexFilterRow>()

    when (type) {
        PgcType.Anime -> {
            rows += versionRow(type, filters.seasonVersion)
            rows += spokenLanguageRow(type, filters.spokenLanguage)
            rows += areaRow(type, filters.area)
            rows += styleRow(type, filters.style)
            rows += yearRow(type, filters.year)
            rows += finishRow(type, filters.isFinish)
            rows += copyrightRow(type, filters.copyright)
            rows += statusRow(type, filters.seasonStatus)
            rows += monthRow(type, filters.seasonMonth)
        }

        PgcType.GuoChuang -> {
            rows += versionRow(type, filters.seasonVersion)
            rows += areaRow(type, filters.area)
            rows += styleRow(type, filters.style)
            rows += yearRow(type, filters.year)
            rows += finishRow(type, filters.isFinish)
            rows += copyrightRow(type, filters.copyright)
            rows += statusRow(type, filters.seasonStatus)
            rows += monthRow(type, filters.seasonMonth)
        }

        PgcType.Movie, PgcType.Tv -> {
            rows += areaRow(type, filters.area)
            rows += styleRow(type, filters.style)
            rows += releaseDateRow(type, filters.releaseDate)
            rows += statusRow(type, filters.seasonStatus)
        }

        PgcType.Documentary -> {
            rows += areaRow(type, filters.area)
            rows += styleRow(type, filters.style)
            rows += releaseDateRow(type, filters.releaseDate)
            rows += producerRow(type, filters.producer)
            rows += statusRow(type, filters.seasonStatus)
        }

        PgcType.Variety -> {
            rows += styleRow(type, filters.style)
            rows += statusRow(type, filters.seasonStatus)
        }
    }

    rows += orderRow(type, filters.order)
    return rows.filter { it.options.size > 1 }
}

/**
 * 构建横幅下方的快捷索引。
 *
 * 文案与网页版分区页的索引模块一致：第一行是排序（热播），第二行是风格，
 * 第三行按分区给地区 / 出品 / 分类 / 类型。
 *
 * @param type 分区。
 */
fun buildQuickIndexRows(type: PgcType): List<PgcQuickIndexRow> {
    val rows = mutableListOf<PgcQuickIndexRow>()

    rows +=
        PgcQuickIndexRow(
            key = PgcIndexFilterKey.Order,
            title = "热播",
            options = IndexOrder.getList(type).map { PgcQuickIndexOption(it.name, labelOf(it, type)) },
        )

    rows +=
        PgcQuickIndexRow(
            key = PgcIndexFilterKey.Style,
            title = "风格",
            options = quickOptions(Style.getList(type)) { labelOf(it) },
        )

    when (type) {
        PgcType.Documentary ->
            rows +=
                PgcQuickIndexRow(
                    key = PgcIndexFilterKey.Producer,
                    title = "出品",
                    options = quickOptions(Producer.getList(type)) { labelOf(it) },
                )

        // 综艺网页版的索引模块没有地区，第三行是付费分类
        PgcType.Variety ->
            rows +=
                PgcQuickIndexRow(
                    key = PgcIndexFilterKey.SeasonStatus,
                    title = "分类",
                    options = quickOptions(SeasonStatus.getList(type)) { labelOf(it) },
                )

        PgcType.GuoChuang ->
            rows +=
                PgcQuickIndexRow(
                    key = PgcIndexFilterKey.SeasonVersion,
                    title = "类型",
                    options = quickOptions(SeasonVersion.getList(type)) { labelOf(it) },
                )

        else ->
            rows +=
                PgcQuickIndexRow(
                    key = PgcIndexFilterKey.Area,
                    title = "地区",
                    options = quickOptions(Area.getList(type)) { labelOf(it, type) },
                )
    }

    return rows
}

// region 行构造

/** 通用行构造：`options` 为「枚举名 to 文案」。 */
private fun row(
    key: String,
    title: String,
    selectedValue: String,
    options: List<Pair<String, String>>,
): PgcIndexFilterRow =
    PgcIndexFilterRow(
        key = key,
        title = title,
        options =
            options.map { (value, label) ->
                PgcIndexFilterOption(value = value, label = label, selected = value == selectedValue)
            },
    )

/** 去掉「全部」并截断到快捷索引长度。 */
private fun <T : Enum<T>> quickOptions(
    all: List<T>,
    labelOf: (T) -> String,
): List<PgcQuickIndexOption> =
    all
        .drop(1)
        .take(QUICK_INDEX_MAX_OPTIONS)
        .map { PgcQuickIndexOption(value = it.name, label = labelOf(it)) }

private fun areaRow(
    type: PgcType,
    selected: Area,
) = row(
    key = PgcIndexFilterKey.Area,
    title = "地区",
    selectedValue = selected.name,
    options = Area.getList(type).map { it.name to labelOf(it, type) },
)

private fun styleRow(
    type: PgcType,
    selected: Style,
) = row(
    key = PgcIndexFilterKey.Style,
    title = "风格",
    selectedValue = selected.name,
    options = Style.getList(type).map { it.name to labelOf(it) },
)

private fun yearRow(
    type: PgcType,
    selected: Year,
) = row(
    key = PgcIndexFilterKey.Year,
    title = "年份",
    selectedValue = selected.name,
    options = Year.getList(type).map { it.name to labelOf(it) },
)

private fun releaseDateRow(
    type: PgcType,
    selected: ReleaseDate,
) = row(
    key = PgcIndexFilterKey.ReleaseDate,
    title = "年份",
    selectedValue = selected.name,
    options = ReleaseDate.getList(type).map { it.name to labelOf(it) },
)

private fun statusRow(
    type: PgcType,
    selected: SeasonStatus,
) = row(
    key = PgcIndexFilterKey.SeasonStatus,
    title = "付费",
    selectedValue = selected.name,
    options = SeasonStatus.getList(type).map { it.name to labelOf(it) },
)

private fun versionRow(
    type: PgcType,
    selected: SeasonVersion,
) = row(
    key = PgcIndexFilterKey.SeasonVersion,
    title = "类型",
    selectedValue = selected.name,
    options = SeasonVersion.getList(type).map { it.name to labelOf(it) },
)

private fun spokenLanguageRow(
    type: PgcType,
    selected: SpokenLanguage,
) = row(
    key = PgcIndexFilterKey.SpokenLanguage,
    title = "配音",
    selectedValue = selected.name,
    options = SpokenLanguage.getList(type).map { it.name to labelOf(it) },
)

private fun finishRow(
    type: PgcType,
    selected: IsFinish,
) = row(
    key = PgcIndexFilterKey.IsFinish,
    title = "状态",
    selectedValue = selected.name,
    options = IsFinish.getList(type).map { it.name to labelOf(it) },
)

private fun copyrightRow(
    type: PgcType,
    selected: Copyright,
) = row(
    key = PgcIndexFilterKey.Copyright,
    title = "版权",
    selectedValue = selected.name,
    options = Copyright.getList(type).map { it.name to labelOf(it) },
)

private fun monthRow(
    type: PgcType,
    selected: SeasonMonth,
) = row(
    key = PgcIndexFilterKey.SeasonMonth,
    title = "季度",
    selectedValue = selected.name,
    options = SeasonMonth.getList(type).map { it.name to labelOf(it) },
)

private fun producerRow(
    type: PgcType,
    selected: Producer,
) = row(
    key = PgcIndexFilterKey.Producer,
    title = "出品",
    selectedValue = selected.name,
    options = Producer.getList(type).map { it.name to labelOf(it) },
)

private fun orderRow(
    type: PgcType,
    selected: IndexOrder,
) = row(
    key = PgcIndexFilterKey.Order,
    title = "排序",
    selectedValue = selected.name,
    options = IndexOrder.getList(type).map { it.name to labelOf(it, type) },
)

// endregion

// region 文案

/**
 * 排序项文案。
 *
 * 综艺网页版用「最多播放 / 最近更新 / 最新上映」，其余分区用标准叫法。
 */
private fun labelOf(
    order: IndexOrder,
    type: PgcType,
): String =
    if (type == PgcType.Variety) {
        when (order) {
            IndexOrder.PlayCount -> "最多播放"
            IndexOrder.UpdateTime -> "最近更新"
            IndexOrder.PublishTime -> "最新上映"
            IndexOrder.Score -> "最高评分"
            else -> labelOf(order)
        }
    } else {
        labelOf(order)
    }

private fun labelOf(order: IndexOrder): String =
    when (order) {
        IndexOrder.UpdateTime -> "更新时间"
        IndexOrder.DanmakuCount -> "弹幕数量"
        IndexOrder.PlayCount -> "播放数量"
        IndexOrder.FollowCount -> "追番人数"
        IndexOrder.Score -> "最高评分"
        IndexOrder.StartTime -> "开播时间"
        IndexOrder.PublishTime -> "上映时间"
    }

/** 电视剧网页版的地区项写作「中国」，其余分区写作「中国大陆」。 */
private fun labelOf(
    area: Area,
    type: PgcType,
): String =
    when (area) {
        Area.All -> "全部"
        Area.MainlandChina -> if (type == PgcType.Tv) "中国" else "中国大陆"
        Area.Japan -> "日本"
        Area.America -> "美国"
        Area.Britain -> "英国"
        Area.Other -> "其他"
        Area.ChinaHongKongTaiwan -> "中国港台"
        Area.Korea -> "韩国"
        Area.France -> "法国"
        Area.Thailand -> "泰国"
        Area.Spain -> "西班牙"
        Area.Germany -> "德国"
        Area.Italy -> "意大利"
    }

private fun labelOf(style: Style): String =
    when (style) {
        Style.All -> "全部"
        Style.Movie -> "电影"
        Style.Original -> "原创"
        Style.Comic -> "漫画改"
        Style.Novel -> "小说改"
        Style.Game -> "游戏改"
        Style.Animation -> "动态漫"
        Style.Puppetry -> "布袋戏"
        Style.HotBlood -> "热血"
        Style.TimeTravel -> "穿越"
        Style.Fantasy -> "奇幻"
        Style.XuanHuan -> "玄幻"
        Style.Fight -> "战斗"
        Style.Funny -> "搞笑"
        Style.Daily -> "日常"
        Style.ScienceFiction -> "科幻"
        Style.Moe -> "萌系"
        Style.Healing -> "治愈"
        Style.School -> "校园"
        Style.Children -> "少儿"
        Style.InstantNoodles -> "泡面"
        Style.InLove -> "恋爱"
        Style.Girl -> "少女"
        Style.Magic -> "魔法"
        Style.Adventure -> "冒险"
        Style.History -> "历史"
        Style.Fiction -> "架空"
        Style.Mecha -> "机战"
        Style.GodDemon -> "神魔"
        Style.VoiceControl -> "声控"
        Style.Sports -> "运动"
        Style.Inspirational -> "励志"
        Style.Music -> "音乐"
        Style.Reasoning -> "推理"
        Style.Club -> "社团"
        Style.WisdomFight -> "智斗"
        Style.Tearjerker -> "催泪"
        Style.Food -> "美食"
        Style.Idol -> "偶像"
        Style.Maiden -> "乙女"
        Style.Workplace -> "职场"
        Style.AncientStyle -> "古风"
        Style.Plot -> "剧情"
        Style.Comedy -> "喜剧"
        Style.Love -> "爱情"
        Style.Action -> "动作"
        Style.Terror -> "恐怖"
        Style.Offense -> "犯罪"
        Style.Thriller -> "惊悚"
        Style.Suspense -> "悬疑"
        Style.War -> "战争"
        Style.Biography -> "传记"
        Style.Family -> "家庭"
        Style.Opera -> "歌剧"
        Style.Documentary -> "纪实"
        Style.Disaster -> "灾难"
        Style.Humanities -> "人文"
        Style.Technology -> "科技"
        Style.Explore -> "探险"
        // 纪录片索引里这一项在网页版显示为「宇宙」
        Style.Universal -> "宇宙"
        Style.CutePet -> "萌宠"
        Style.Social -> "社会"
        Style.Animal -> "动物"
        Style.Nature -> "自然"
        Style.Medical -> "医疗"
        Style.Military -> "军事"
        Style.Crime -> "罪案"
        Style.Mystery -> "神秘"
        Style.Travel -> "旅行"
        Style.MartialArts -> "武侠"
        Style.Youth -> "青春"
        Style.City -> "都市"
        Style.AncientCostume -> "古装"
        Style.SpyWar -> "谍战"
        Style.Classic -> "经典"
        Style.Emotion -> "情感"
        Style.Myth -> "神话"
        Style.Age -> "年代"
        Style.Rural -> "农村"
        Style.CriminalInvestigation -> "刑侦"
        Style.MilitaryLife -> "军旅"
        Style.Interview -> "访谈"
        Style.TalkShow -> "脱口秀"
        Style.RealityShow -> "真人秀"
        Style.Selection -> "选秀"
        Style.Tourism -> "旅游"
        Style.Concert -> "演唱会"
        Style.ParentChild -> "亲子"
        Style.EveningParty -> "晚会"
        Style.Cultivate -> "养成"
        Style.Culture -> "文化"
        Style.SpecialEffects -> "特摄"
        Style.ShortPlay -> "短剧"
        Style.ShortFilm -> "短片"
    }

private fun labelOf(year: Year): String =
    when (year) {
        Year.All -> "全部"
        Year.Year2026 -> "2026"
        Year.Year2025 -> "2025"
        Year.Year2024 -> "2024"
        Year.Year2023 -> "2023"
        Year.Year2022 -> "2022"
        Year.Year2021 -> "2021"
        Year.Year2020 -> "2020"
        Year.Year2019 -> "2019"
        Year.Year2018 -> "2018"
        Year.Year2017 -> "2017"
        Year.Year2016 -> "2016"
        Year.Year2015 -> "2015"
        Year.Year2014_2010 -> "2014-2010"
        Year.Year2009_2005 -> "2009-2005"
        Year.Year2004_2000 -> "2004-2000"
        Year.Year199x -> "90年代"
        Year.Year198x -> "80年代"
        Year.Earlier -> "更早"
    }

private fun labelOf(date: ReleaseDate): String =
    when (date) {
        ReleaseDate.All -> "全部"
        ReleaseDate.Year2026 -> "2026"
        ReleaseDate.Year2025 -> "2025"
        ReleaseDate.Year2024 -> "2024"
        ReleaseDate.Year2023 -> "2023"
        ReleaseDate.Year2022 -> "2022"
        ReleaseDate.Year2021 -> "2021"
        ReleaseDate.Year2020 -> "2020"
        ReleaseDate.Year2019 -> "2019"
        ReleaseDate.Year2018 -> "2018"
        ReleaseDate.Year2017 -> "2017"
        ReleaseDate.Year2016 -> "2016"
        ReleaseDate.Year2015_2010 -> "2015-2010"
        ReleaseDate.Year2009_2005 -> "2009-2005"
        ReleaseDate.Year2004_2000 -> "2004-2000"
        ReleaseDate.Year199x -> "90年代"
        ReleaseDate.Year198x -> "80年代"
        ReleaseDate.Earlier -> "更早"
    }

private fun labelOf(status: SeasonStatus): String =
    when (status) {
        SeasonStatus.All -> "全部"
        SeasonStatus.Free -> "免费"
        SeasonStatus.Paid -> "付费"
        SeasonStatus.Prime -> "大会员"
    }

private fun labelOf(version: SeasonVersion): String =
    when (version) {
        SeasonVersion.All -> "全部"
        SeasonVersion.FeatureFilm -> "正片"
        SeasonVersion.Movies -> "电影"
        SeasonVersion.Other -> "其他"
    }

private fun labelOf(language: SpokenLanguage): String =
    when (language) {
        SpokenLanguage.All -> "全部"
        SpokenLanguage.OriginalSoundtrack -> "原声"
        SpokenLanguage.ChineseDubbing -> "中文配音"
    }

private fun labelOf(finish: IsFinish): String =
    when (finish) {
        IsFinish.All -> "全部"
        IsFinish.Finished -> "完结"
        IsFinish.Serialization -> "连载"
    }

private fun labelOf(copyright: Copyright): String =
    when (copyright) {
        Copyright.All -> "全部"
        Copyright.Exclusive -> "独家"
        Copyright.Other -> "其他"
    }

private fun labelOf(month: SeasonMonth): String =
    when (month) {
        SeasonMonth.All -> "全部"
        SeasonMonth.January -> "1月"
        SeasonMonth.April -> "4月"
        SeasonMonth.July -> "7月"
        SeasonMonth.October -> "10月"
    }

private fun labelOf(producer: Producer): String =
    when (producer) {
        Producer.All -> "全部"
        Producer.BBC -> "BBC"
        Producer.NHK -> "NHK"
        Producer.SKY -> "SKY"
        Producer.CCTV -> "央视"
        Producer.ITV -> "ITV"
        Producer.HistoryChannel -> "历史频道"
        Producer.DiscoveryChannel -> "探索频道"
        Producer.SatelliteTV -> "卫视"
        Producer.SelfMade -> "自制"
        Producer.ZDF -> "ZDF"
        Producer.Cooperation -> "合作机构"
        Producer.DomesticOther -> "国内其他"
        Producer.ForeignOther -> "国外其他"
        Producer.NationalGeographic -> "国家地理"
        Producer.Sony -> "索尼"
        Producer.Universal -> "环球"
        Producer.Paramount -> "派拉蒙"
        Producer.Warner -> "华纳"
        Producer.Disney -> "迪士尼"
        Producer.HBO -> "HBO"
    }

// endregion
