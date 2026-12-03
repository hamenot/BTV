package dev.frost819.newbv.biliapi.entity

/**
 * 字幕列表因未登录而未下发。
 *
 * B 站 AI 字幕（`ai-zh` / `ai-en` …）只在登录态返回：匿名请求 `/x/player/wbi/v2`
 * 时 `subtitles` 为空且 `need_login_subtitle = true`。调用方据此区分
 * "视频本来没有字幕" 与 "登录后才有字幕"，给出可诊断的提示而不是静默空列表。
 */
class SubtitleLoginRequiredException(
    message: String = "AI 字幕需要登录后才能获取",
) : RuntimeException(message)
