package dev.frost819.newbv.biliapi.entity.video

// TODO 将 lanDoc 内括号的内容分离出来，将其作为 Badge 显示

/**
 * 字幕
 *
 * @param id 字幕 id
 * @param lang 字幕语言，例如 zh-Hant ai-zh ai-en
 * @param langDoc 字幕语言名称
 * @param url 字幕地址
 * @param type 字幕类型 人工/AI
 * @param aiType AI 字幕类型 生成/翻译
 * @param aiStatus AI 字幕状态
 */
data class Subtitle(
    val id: Long,
    val lang: String,
    val langDoc: String,
    val url: String,
    var type: SubtitleType,
    val aiType: SubtitleAiType,
    var aiStatus: SubtitleAiStatus,
) {
    /**
     * 是否为 AI 字幕。
     *
     * 判定只看 [type]。[aiStatus] 表示曝光/辅助等展示状态，不能用来判断"是不是 AI"。
     */
    val isAi: Boolean
        get() = type == SubtitleType.AI

    /**
     * 字幕菜单展示名。
     *
     * 2026 年起 B 站下发的 AI 轨道 `lan_doc` 已不再带"（AI 生成）"后缀（直接是"中文"/"English"），
     * 与人工字幕同名。这里按 [type] 与 [aiType] 补回标识，满足 PRD 3.9.5 的"(AI)"要求。
     */
    val displayName: String
        get() =
            when {
                !isAi -> langDoc
                aiType == SubtitleAiType.Translate -> "$langDoc (AI 翻译)"
                else -> "$langDoc (AI)"
            }

    companion object {
        fun fromSubtitleItem(data: dev.frost819.newbv.biliapi.http.entity.video.VideoMoreInfo.SubtitleItem) =
            Subtitle(
                id = data.id,
                lang = data.lan,
                langDoc = data.lanDoc,
                url = data.subtitleUrl.toPlayableUrl(),
                type =
                    when (data.type) {
                        0 -> SubtitleType.CC
                        1 -> SubtitleType.AI
                        else -> SubtitleType.CC
                    },
                aiType =
                    when (data.aiType) {
                        0 -> SubtitleAiType.Normal
                        1 -> SubtitleAiType.Translate
                        else -> SubtitleAiType.Normal
                    },
                aiStatus =
                    when (data.aiStatus) {
                        0 -> SubtitleAiStatus.None
                        1 -> SubtitleAiStatus.Exposure
                        2 -> SubtitleAiStatus.Assist
                        else -> SubtitleAiStatus.None
                    },
            )

        fun fromSubtitleItem(data: dev.frost819.newbv.biliapi.http.entity.video.VideoSubtitleInfo.SubtitleItem) =
            Subtitle(
                // id 为 int64，超过 JS 安全整数范围，服务端同时下发 id_str，优先用字符串还原精度
                id = data.idStr.toLongOrNull() ?: data.id,
                lang = data.lan,
                langDoc = data.lanDoc,
                // 主用 v1 地址；v2 地址是编码后的跳转地址，仅在 v1 缺失时兜底
                url = data.subtitleUrl.toPlayableUrl().ifBlank { data.subtitleUrlV2.toPlayableUrl() },
                type =
                    when (data.type) {
                        1 -> SubtitleType.AI
                        else -> SubtitleType.CC
                    },
                aiType =
                    when (data.aiType) {
                        1 -> SubtitleAiType.Translate
                        else -> SubtitleAiType.Normal
                    },
                aiStatus =
                    when (data.aiStatus) {
                        1 -> SubtitleAiStatus.Exposure
                        2 -> SubtitleAiStatus.Assist
                        else -> SubtitleAiStatus.None
                    },
            )

        fun fromSubtitleItem(data: bilibili.community.service.dm.v1.SubtitleItem) =
            Subtitle(
                id = data.id,
                lang = data.lan,
                langDoc = data.lanDoc,
                url = data.subtitleUrl.toPlayableUrl(),
                type =
                    when (data.type) {
                        bilibili.community.service.dm.v1.SubtitleType.CC -> SubtitleType.CC
                        bilibili.community.service.dm.v1.SubtitleType.AI -> SubtitleType.AI
                        else -> SubtitleType.CC
                    },
                aiType =
                    when (data.aiType) {
                        bilibili.community.service.dm.v1.SubtitleAiType.Normal -> SubtitleAiType.Normal
                        bilibili.community.service.dm.v1.SubtitleAiType.Translate -> SubtitleAiType.Translate
                        else -> SubtitleAiType.Normal
                    },
                aiStatus =
                    when (data.aiStatus) {
                        bilibili.community.service.dm.v1.SubtitleAiStatus.None -> SubtitleAiStatus.None
                        bilibili.community.service.dm.v1.SubtitleAiStatus.Exposure -> SubtitleAiStatus.Exposure
                        bilibili.community.service.dm.v1.SubtitleAiStatus.Assist -> SubtitleAiStatus.Assist
                        else -> SubtitleAiStatus.None
                    },
            )
    }
}

enum class SubtitleType {
    CC,
    AI,
}

enum class SubtitleAiType {
    Normal,
    Translate,
}

enum class SubtitleAiStatus {
    None,
    Exposure,
    Assist,
}

/**
 * 把服务端下发的协议相对地址补全为可直接请求的地址。
 *
 * 字幕地址（含 AI 字幕的 `//aisubtitle.hdslb.com/...`）都是协议相对的，
 * 直接交给 HTTP 客户端会被当成非法 URL，表现为"字幕轨道有、内容加载不出来"。
 */
private fun String.toPlayableUrl(): String =
    when {
        isBlank() -> ""
        startsWith("//") -> "https:$this"
        else -> this
    }
