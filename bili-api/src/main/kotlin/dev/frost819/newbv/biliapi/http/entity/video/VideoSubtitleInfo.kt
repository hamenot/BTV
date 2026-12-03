package dev.frost819.newbv.biliapi.http.entity.video

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * `/x/player/wbi/v2` 响应中与字幕相关的部分。
 *
 * 该接口同时承载播放进度、弹幕蒙版等大量字段，[VideoMoreInfo] 是全字段严格模型：
 * 任何一个字段被服务端增删都会让整个响应解析失败，字幕列表随之变空。
 * 字幕只需要 `subtitle` 与 `need_login_subtitle`，因此字幕链路单独用本模型解析，
 * 其余字段变化不再影响字幕（见 [dev.frost819.newbv.biliapi.repositories.VideoPlayRepository.getSubtitle]）。
 *
 * @param needLoginSubtitle 字幕列表因未登录而不下发（B 站 AI 字幕必须登录才可见）
 * @param subtitle 字幕信息，未登录或视频无字幕时为 null
 */
@Serializable
data class VideoSubtitleInfo(
    @SerialName("need_login_subtitle")
    val needLoginSubtitle: Boolean = false,
    val subtitle: SubtitleInfo? = null,
) {
    /** 可用字幕轨道，[subtitle] 为空时返回空列表。 */
    val subtitles: List<SubtitleItem>
        get() = subtitle?.subtitles.orEmpty()

    /**
     * 字幕信息。
     *
     * @param allowSubmit 是否允许提交字幕
     * @param subtitles 字幕轨道列表（人工字幕与 AI 字幕混排）
     */
    @Serializable
    data class SubtitleInfo(
        @SerialName("allow_submit")
        val allowSubmit: Boolean = false,
        val subtitles: List<SubtitleItem> = emptyList(),
    )

    /**
     * 字幕轨道。
     *
     * 全部字段都带默认值：服务端下发 AI 轨道时会省略部分字段（如 `ai_status`），
     * 缺字段只应让该条轨道退化，不能让整个列表解析失败。
     *
     * @param id 字幕 id（int64，超过 JS 安全整数范围，以 [idStr] 为准）
     * @param idStr 字幕 id 字符串
     * @param lan 语言代码，AI 字幕形如 `ai-zh`、`ai-en`
     * @param lanDoc 语言名称，2026 年起 AI 轨道不再带"（AI 生成）"后缀
     * @param subtitleUrl 字幕正文地址（协议相对，`//aisubtitle.hdslb.com/...`）
     * @param subtitleUrlV2 新版正文地址（`//subtitle.bilibili.com/...`，路径经过编码，
     *                       网页播放器解码后使用；仅在 [subtitleUrl] 为空时兜底）
     * @param type 字幕类型 0=CC 1=AI
     * @param aiType AI 子类型 0=识别 1=翻译
     * @param aiStatus AI 状态 0=None 1=Exposure 2=Assist
     * @param isLock 是否锁定
     */
    @Serializable
    data class SubtitleItem(
        val id: Long = 0L,
        @SerialName("id_str")
        val idStr: String = "",
        val lan: String = "",
        @SerialName("lan_doc")
        val lanDoc: String = "",
        @SerialName("subtitle_url")
        val subtitleUrl: String = "",
        @SerialName("subtitle_url_v2")
        val subtitleUrlV2: String = "",
        val type: Int = 0,
        @SerialName("ai_type")
        val aiType: Int = 0,
        @SerialName("ai_status")
        val aiStatus: Int = 0,
        @SerialName("is_lock")
        val isLock: Boolean = false,
    )
}
