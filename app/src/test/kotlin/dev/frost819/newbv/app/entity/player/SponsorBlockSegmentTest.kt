package dev.frost819.newbv.app.entity.player

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * [SponsorBlockSegmentDto] → [SponsorBlockSegment] 映射与类别过滤的单元测试。
 *
 * 样本取自社区服务端真实响应（含 `skip` / `mute` / `full` 三种动作），
 * 覆盖「何种记录才算可跳过区间」这一核心判定。
 */
class SponsorBlockSegmentTest {
    private fun dto(
        category: String = "sponsor",
        actionType: String = "skip",
        segment: List<Double> = listOf(10.0, 20.0),
        cid: String = "1",
    ) = SponsorBlockSegmentDto(
        cid = cid,
        category = category,
        actionType = actionType,
        segment = segment,
        uuid = "uuid-1",
    )

    @Test
    fun `skip action yields skippable segment`() {
        val segment = dto().toSegment()

        assertThat(segment).isNotNull()
        assertThat(segment!!.category).isEqualTo(SponsorBlockCategory.SPONSOR)
        assertThat(segment.skippable).isTrue()
        assertThat(segment.startMs).isEqualTo(10_000L)
        assertThat(segment.endMs).isEqualTo(20_000L)
    }

    @Test
    fun `mute action is kept as marker only`() {
        val segment = dto(actionType = "mute", segment = listOf(173.747, 174.241)).toSegment()

        assertThat(segment).isNotNull()
        assertThat(segment!!.skippable).isFalse()
        assertThat(segment.startSec).isWithin(0.001).of(173.747)
    }

    @Test
    fun `poi action is kept as marker only`() {
        val segment = dto(category = "poi_highlight", actionType = "poi", segment = listOf(100.0, 120.0)).toSegment()

        assertThat(segment).isNotNull()
        assertThat(segment!!.skippable).isFalse()
    }

    @Test
    fun `full action is dropped as whole video label`() {
        // 整片标签的 segment 恒为 [0,0]，不会走到区间校验之外的任何路径。
        assertThat(dto(actionType = "full", segment = listOf(0.0, 0.0)).toSegment()).isNull()
    }

    @Test
    fun `unknown action type is dropped`() {
        assertThat(dto(actionType = "teleport").toSegment()).isNull()
    }

    @Test
    fun `unknown category is dropped`() {
        assertThat(dto(category = "not_a_category").toSegment()).isNull()
    }

    @Test
    fun `incomplete or inverted segment is dropped`() {
        assertThat(dto(segment = listOf(10.0)).toSegment()).isNull()
        assertThat(dto(segment = emptyList()).toSegment()).isNull()
        assertThat(dto(segment = listOf(20.0, 20.0)).toSegment()).isNull()
        assertThat(dto(segment = listOf(20.0, 10.0)).toSegment()).isNull()
    }

    @Test
    fun `skippableFor respects enabled categories`() {
        val segments =
            listOf(
                dto(category = "sponsor").toSegment()!!,
                dto(category = "intro").toSegment()!!,
            )

        // intro 默认关闭，未做配置（空串）时只跳过 sponsor。
        assertThat(segments.skippableFor("")).containsExactly(segments[0])
        // 显式打开 intro 后两者都跳过。
        assertThat(segments.skippableFor("sponsor,intro")).hasSize(2)
        // 只开 intro 时 sponsor 被过滤掉。
        assertThat(segments.skippableFor("intro")).containsExactly(segments[1])
    }

    @Test
    fun `markersFor keeps non skippable categories in range`() {
        val poi = dto(category = "poi_highlight", actionType = "poi", segment = listOf(5.0, 6.0)).toSegment()!!
        val sponsor = dto(category = "sponsor", segment = listOf(10.0, 20.0)).toSegment()!!

        assertThat(listOf(poi, sponsor).markersFor("sponsor,poi_highlight")).hasSize(2)
        assertThat(listOf(poi, sponsor).markersFor("sponsor")).containsExactly(sponsor)
    }

    @Test
    fun `parseSponsorBlockCategories falls back to defaults on blank input`() {
        val defaults = parseSponsorBlockCategories("")

        assertThat(defaults).contains(SponsorBlockCategory.SPONSOR)
        assertThat(defaults).contains(SponsorBlockCategory.SELFPROMO)
        assertThat(defaults).contains(SponsorBlockCategory.INTERACTION)
        assertThat(defaults).contains(SponsorBlockCategory.POI_HIGHLIGHT)
        assertThat(defaults).doesNotContain(SponsorBlockCategory.INTRO)
    }

    @Test
    fun `parseSponsorBlockCategories ignores unknown and blank entries`() {
        val parsed = parseSponsorBlockCategories(" sponsor , ,nope,intro ")

        assertThat(parsed).containsExactly(SponsorBlockCategory.SPONSOR, SponsorBlockCategory.INTRO)
    }

    @Test
    fun `defaultCodes matches defaultEnabled flags`() {
        assertThat(SponsorBlockCategory.defaultCodes())
            .containsExactly("sponsor", "selfpromo", "interaction", "poi_highlight")
    }

    @Test
    fun `new categories are parsed from server codes`() {
        assertThat(SponsorBlockCategory.fromCode("padding")).isEqualTo(SponsorBlockCategory.PADDING)
        assertThat(SponsorBlockCategory.fromCode("jumpscare")).isEqualTo(SponsorBlockCategory.JUMPSCARE)
        assertThat(SponsorBlockCategory.JUMPSCARE.skipSupported).isFalse()
        assertThat(SponsorBlockCategory.PADDING.skipSupported).isTrue()
    }
}
