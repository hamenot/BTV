package dev.frost819.newbv.biliapi.http.entity.video

import com.google.common.truth.Truth.assertThat
import dev.frost819.newbv.biliapi.http.entity.BiliResponse
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Test

/**
 * [VideoSubtitleInfo] 解析测试。
 *
 * 样本取自 2026 年网页播放器实际下发的 AI 字幕响应：AI 轨道与人工字幕混排，
 * 轨道上带有 `subtitle_url_v2` 等新增字段，且部分轨道省略 `is_lock` / `ai_type`。
 */
class VideoSubtitleInfoTest {
    private val json =
        Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
        }

    @Test
    fun `parses ai tracks mixed with human subtitle and ignores unknown fields`() {
        val payload =
            """
            {"code":0,"message":"OK","data":{
              "aid":115881489209129,"cid":36435368445,"need_login_subtitle":false,
              "subtitle":{
                "allow_submit":false,"lan":"","lan_doc":"",
                "subtitle_position":null,"font_size_type":0,
                "subtitles":[
                  {"id":1929893582731638016,"id_str":"1929893582731638016","lan":"ai-zh",
                   "lan_doc":"中文","is_lock":false,
                   "subtitle_url":"//aisubtitle.hdslb.com/bfs/ai_subtitle/prod/zh.json",
                   "subtitle_url_v2":"//subtitle.bilibili.com/S%13%1BP","type":1,
                   "ai_type":0,"ai_status":2},
                  {"id":1930499805260379136,"lan":"ai-en","lan_doc":"English",
                   "subtitle_url":"//aisubtitle.hdslb.com/bfs/ai_subtitle/prod/en.json",
                   "type":1,"ai_status":2},
                  {"lan":"zh-Hans","lan_doc":"中文（简体）","subtitle_url":"","type":0}
                ]
              }
            }}
            """.trimIndent()

        val data = json.decodeFromString<BiliResponse<VideoSubtitleInfo>>(payload).data!!

        assertThat(data.needLoginSubtitle).isFalse()
        assertThat(data.subtitles).hasSize(3)

        val zh = data.subtitles[0]
        // int64 超出 JS 安全整数范围，必须按位还原
        assertThat(zh.id).isEqualTo(1929893582731638016L)
        assertThat(zh.lan).isEqualTo("ai-zh")
        assertThat(zh.type).isEqualTo(1)
        assertThat(zh.aiStatus).isEqualTo(2)
        assertThat(zh.subtitleUrlV2).isEqualTo("//subtitle.bilibili.com/S%13%1BP")

        // 第二条轨道省略了 is_lock / ai_type / id_str，缺失字段退化而不是整体解析失败
        val en = data.subtitles[1]
        assertThat(en.lan).isEqualTo("ai-en")
        assertThat(en.isLock).isFalse()
        assertThat(en.aiType).isEqualTo(0)
        assertThat(en.idStr).isEmpty()

        // 未登录/降级时会下发没有地址的轨道
        assertThat(data.subtitles[2].subtitleUrl).isEmpty()
    }

    @Test
    fun `parses need login flag when subtitle is hidden`() {
        val payload = """{"code":0,"message":"OK","data":{"need_login_subtitle":true}}"""

        val data = json.decodeFromString<BiliResponse<VideoSubtitleInfo>>(payload).data!!

        assertThat(data.needLoginSubtitle).isTrue()
        assertThat(data.subtitles).isEmpty()
    }
}
