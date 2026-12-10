package dev.frost819.newbv.app.entity.player

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * 空降助手（SponsorBlock）片段类别。
 *
 * 与社区 fork（<https://github.com/BilibiliSponsorBlock/plugin>）服务端的类别定义对齐，
 * 权威来源为该 fork 服务端配置 `src/config/categoryDefinitions.ts` 的 `CATEGORY_DEFINITIONS`：
 * 每个类别可用的动作（`skip` / `mute` / `full` / `poi`）。
 * [colorHex] 取自该插件的进度条默认配色，便于跨端认知一致。
 *
 * **只收录会产生「可跳过区间」的类别**：
 * `exclusive_access`、`aigc_*` 只有 `full` 动作（服务端返回 `segment: [0,0]` 表示整支视频，
 * 属视频级标签而非区间），本实现无可展示位置，故不收录——它们会被 [SponsorBlockSegmentDto.toSegment]
 * 以「区间不完整」丢弃，与播放表现一致。`jumpscare` 只有 `mute` 动作，本实现不做静音，
 * 只把它画成进度条标记（[skippable] = false）。
 *
 * @param code 服务端类别码
 * @param displayName 中文显示名
 * @param colorHex 进度条标记颜色（ARGB）
 * @param defaultEnabled 未做用户配置时的默认启用状态
 * @param skipSupported 该类别的片段能否参与自动跳过（false = 仅做进度条标记）
 */
enum class SponsorBlockCategory(
    val code: String,
    val displayName: String,
    val colorHex: Long,
    val defaultEnabled: Boolean,
    val skipSupported: Boolean = true,
) {
    /** 赞助广告（恰饭推广段）。 */
    SPONSOR("sponsor", "赞助广告", 0xFF00D400, true),

    /** 自我推广（给自己频道/商品打广告）。 */
    SELFPROMO("selfpromo", "自我推广", 0xFFFFFF00, true),

    /** 三连/关注提醒。 */
    INTERACTION("interaction", "三连提醒", 0xFFCC00FF, true),

    /** 开场动画。 */
    INTRO("intro", "开场动画", 0xFF00FFFF, false),

    /** 结尾动画/致谢。 */
    OUTRO("outro", "结尾动画", 0xFF0202ED, false),

    /** 预告/回顾。 */
    PREVIEW("preview", "预告/回顾", 0xFF008FD6, false),

    /** 无关闲聊填充。 */
    FILLER("filler", "无关闲聊", 0xFF7300FF, false),

    /** 非音乐部分（音乐视频中的闲聊段）。 */
    MUSIC_OFFTOPIC("music_offtopic", "非音乐部分", 0xFFFF9900, false),

    /** 片尾黑屏 / 静默填充段（社区标为 padding，不计入覆盖率统计）。 */
    PADDING("padding", "片尾填充", 0xFF1400C8, false),

    /**
     * 精彩时刻（空降点）。该类别只做进度条标记，不参与自动跳过。
     */
    POI_HIGHLIGHT("poi_highlight", "精彩时刻(仅标记)", 0xFFFF1684, true, skipSupported = false),

    /**
     * 惊吓片段（跳吓）。服务端只提供 `mute` 动作，本实现不做静音，仅做进度条标记。
     */
    JUMPSCARE("jumpscare", "惊吓片段(仅标记)", 0xFFDD2222, false, skipSupported = false),
    ;

    companion object {
        /** 按服务端类别码解析，未知类别返回 null。 */
        fun fromCode(code: String): SponsorBlockCategory? = entries.firstOrNull { it.code == code }

        /** 默认启用的类别码列表。 */
        fun defaultCodes(): List<String> = entries.filter { it.defaultEnabled }.map { it.code }
    }
}

/**
 * 已解析的空降片段（领域模型）。
 *
 * @param uuid 片段唯一 ID（用于跳过去重）
 * @param category 类别
 * @param startSec 起始秒
 * @param endSec 结束秒
 * @param skippable 是否参与自动跳过（poi_highlight 仅做标记）
 */
data class SponsorBlockSegment(
    val uuid: String,
    val category: SponsorBlockCategory,
    val startSec: Double,
    val endSec: Double,
    val skippable: Boolean,
) {
    /** 起始毫秒。 */
    val startMs: Long get() = (startSec * 1000).toLong()

    /** 结束毫秒。 */
    val endMs: Long get() = (endSec * 1000).toLong()

    /** 片段时长（秒）。 */
    val durationSec: Double get() = endSec - startSec
}

/**
 * 空降片段启用类别解析。
 *
 * @param raw Prefs 中的逗号分隔类别码字符串（空 = 默认类别）。
 * @return 启用的类别集合。
 */
fun parseSponsorBlockCategories(raw: String): Set<SponsorBlockCategory> {
    if (raw.isBlank()) {
        return SponsorBlockCategory.entries.filter { it.defaultEnabled }.toSet()
    }
    return raw
        .split(",")
        .mapNotNull { SponsorBlockCategory.fromCode(it.trim()) }
        .toSet()
}

/**
 * 过滤出当前偏好下参与自动跳过的片段（按播放位置查找用）。
 */
fun List<SponsorBlockSegment>.skippableFor(prefCategoriesRaw: String): List<SponsorBlockSegment> {
    val enabled = parseSponsorBlockCategories(prefCategoriesRaw)
    return filter { it.skippable && it.category in enabled }
}

/**
 * 过滤出当前偏好下需要绘制进度条标记的片段。
 */
fun List<SponsorBlockSegment>.markersFor(prefCategoriesRaw: String): List<SponsorBlockSegment> {
    val enabled = parseSponsorBlockCategories(prefCategoriesRaw)
    return filter { it.category in enabled }
}

/**
 * 社区 `/api/skipSegments` 片段 DTO。
 *
 * 服务端为 SponsorBlock 兼容实现（社区 fork 的 server 端），响应示例：
 * ```json
 * [{"cid":"42789702998","category":"sponsor","actionType":"skip",
 *   "segment":[336.209,416.439],"UUID":"...","videoDuration":997,
 *   "locked":0,"votes":0,"description":""}]
 * ```
 *
 * `actionType` 可能为 `skip`（可跳过区间）、`mute`（建议静音区间）、`poi`（空降点）、
 * `full`（整支视频的标签，`segment` 恒为 `[0,0]`）。
 *
 * @param cid 分 P 的 CID（字符串形式）；`"0"` / 空视为整支视频通用。
 */
@Serializable
data class SponsorBlockSegmentDto(
    val cid: String = "0",
    val category: String = "",
    val actionType: String = "skip",
    /** [起始秒, 结束秒]。 */
    val segment: List<Double> = emptyList(),
    @SerialName("UUID") val uuid: String = "",
    val videoDuration: Double = 0.0,
    val votes: Int = 0,
    val description: String = "",
) {
    /**
     * 转为领域模型；无法解析时返回 null。
     *
     * 丢弃的情形：类别未知、区间不完整或非正长度（含 `full` 的 `[0,0]`）、
     * 动作为 `full`（视频级标签）。`mute` / `poi` 保留为仅标记的片段。
     */
    fun toSegment(): SponsorBlockSegment? {
        if (segment.size < 2) return null
        val category = SponsorBlockCategory.fromCode(category) ?: return null
        // `full` 是「整支视频属该类」的标签，segment 为 [0,0]，不是可展示区间。
        if (actionType.equals("full", ignoreCase = true)) return null
        val action = actionType.lowercase()
        if (action != "skip" && action != "mute" && action != "poi") return null
        val start = segment[0]
        val end = segment[1]
        if (end <= start) return null
        return SponsorBlockSegment(
            uuid = uuid,
            category = category,
            startSec = start,
            endSec = end,
            // 仅「skip 动作 + 该类别支持跳过」的片段参与自动跳过，其余只画进度条标记。
            skippable = action == "skip" && category.skipSupported,
        )
    }
}
