package dev.frost819.newbv.app.network

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test

/**
 * [SponsorBlockApi] 目录解析与节点调度逻辑的单元测试。
 *
 * 只覆盖纯逻辑（目录解析、节点排序、冷却与优先节点记忆），
 * 不发真实网络请求：`getSegments` 的网络路径由节点可用性与接口契约保证，
 * 这里把易随社区目录格式变化的解析部分用固定样本锁死。
 */
class SponsorBlockApiTest {
    private val prts = SponsorBlockApi.SponsorBlockNode("https://bsb.prts.cc", primary = true)
    private val mugendai = SponsorBlockApi.SponsorBlockNode("https://bsb.mugendaimewtype.com", primary = true)
    private val mirrorA = SponsorBlockApi.SponsorBlockNode("https://120-25-171-215.sslip.io", primary = false)
    private val mirrorB = SponsorBlockApi.SponsorBlockNode("https://bsb.nekoha149.dpdns.org", primary = false)

    @AfterEach
    fun tearDown() {
        SponsorBlockApi.resetForTesting()
    }

    @Test
    fun `parseCatalog reads servers array with role and url`() {
        val text =
            """
            {"schemaVersion":4,"updatedAt":"2026-12-07T00:00:00.000Z","servers":[
              {"url":"https://bsb.prts.cc","role":"primary","region":"SG"},
              {"url":"https://bsb.nekoha149.dpdns.org","role":"mirror","region":"HK"}
            ]}
            """.trimIndent()

        val nodes = SponsorBlockApi.parseCatalog(text)

        assertThat(nodes).hasSize(2)
        assertThat(nodes[0].url).isEqualTo("https://bsb.prts.cc")
        assertThat(nodes[0].primary).isTrue()
        assertThat(nodes[1].url).isEqualTo("https://bsb.nekoha149.dpdns.org")
        assertThat(nodes[1].primary).isFalse()
    }

    @Test
    fun `parseCatalog sorts primary nodes before mirrors`() {
        val text =
            """
            {"servers":[
              {"url":"https://mirror.example.com","role":"mirror"},
              {"url":"https://primary.example.com","role":"primary"}
            ]}
            """.trimIndent()

        val nodes = SponsorBlockApi.parseCatalog(text)

        assertThat(nodes.map { it.url })
            .containsExactly("https://primary.example.com", "https://mirror.example.com")
            .inOrder()
    }

    @Test
    fun `parseCatalog accepts top level array and nodes key`() {
        val asArray = """[{"url":"https://a.example.com","role":"primary"}]"""
        val asNodes = """{"nodes":[{"url":"https://b.example.com","role":"mirror"}]}"""

        assertThat(SponsorBlockApi.parseCatalog(asArray).single().url).isEqualTo("https://a.example.com")
        assertThat(SponsorBlockApi.parseCatalog(asNodes).single().url).isEqualTo("https://b.example.com")
    }

    @Test
    fun `parseCatalog skips entries without usable url or wrong scheme`() {
        val text =
            """
            {"servers":[
              {"role":"primary"},
              {"url":"","role":"primary"},
              {"url":"ftp://nope.example.com","role":"mirror"},
              {"url":"https://ok.example.com","role":"mirror"}
            ]}
            """.trimIndent()

        val nodes = SponsorBlockApi.parseCatalog(text)

        assertThat(nodes.map { it.url }).containsExactly("https://ok.example.com")
    }

    @Test
    fun `parseCatalog returns empty on malformed json or missing servers`() {
        assertThat(SponsorBlockApi.parseCatalog("not json")).isEmpty()
        assertThat(SponsorBlockApi.parseCatalog("""{"schemaVersion":4}""")).isEmpty()
        assertThat(SponsorBlockApi.parseCatalog("""{"servers":[]}""")).isEmpty()
    }

    @Test
    fun `parseCatalog trims trailing slash and prefers primary role on duplicate url`() {
        val text =
            """
            {"servers":[
              {"url":"https://dup.example.com/","role":"mirror"},
              {"url":"https://dup.example.com","role":"primary"}
            ]}
            """.trimIndent()

        val nodes = SponsorBlockApi.parseCatalog(text)

        assertThat(nodes).hasSize(1)
        assertThat(nodes.single().url).isEqualTo("https://dup.example.com")
        assertThat(nodes.single().primary).isTrue()
    }

    @Test
    fun `orderedNodes puts primary first when no node succeeded yet`() =
        kotlinx.coroutines.runBlocking {
            SponsorBlockApi.setNodesForTesting(listOf(mirrorB, prts, mirrorA, mugendai))

            val ordered = SponsorBlockApi.orderedNodes()

            assertThat(ordered.map { it.url })
                .containsExactly(prts.url, mugendai.url, mirrorB.url, mirrorA.url)
                .inOrder()
        }

    @Test
    fun `orderedNodes prefers last successful node ahead of primaries`() =
        kotlinx.coroutines.runBlocking {
            SponsorBlockApi.setNodesForTesting(listOf(prts, mugendai, mirrorA, mirrorB))
            SponsorBlockApi.markNodeSucceededForTesting(mirrorA.url)

            val ordered = SponsorBlockApi.orderedNodes()

            assertThat(ordered.first().url).isEqualTo(mirrorA.url)
            assertThat(ordered).hasSize(4)
        }

    @Test
    fun `orderedNodes skips nodes in cooldown`() =
        kotlinx.coroutines.runBlocking {
            SponsorBlockApi.setNodesForTesting(listOf(prts, mugendai, mirrorA))
            SponsorBlockApi.markNodeFailedForTesting(prts.url)

            val ordered = SponsorBlockApi.orderedNodes()

            assertThat(ordered.map { it.url }).doesNotContain(prts.url)
            assertThat(ordered).hasSize(2)
        }

    @Test
    fun `orderedNodes falls back to all nodes when every node is cooling down`() =
        kotlinx.coroutines.runBlocking {
            SponsorBlockApi.setNodesForTesting(listOf(prts, mugendai))
            SponsorBlockApi.markNodeFailedForTesting(prts.url)
            SponsorBlockApi.markNodeFailedForTesting(mugendai.url)

            val ordered = SponsorBlockApi.orderedNodes()

            // 全部冷却时不能返回空列表，否则永远查不到数据。
            assertThat(ordered).hasSize(2)
        }

    @Test
    fun `markNodeFailedForTesting clears preferred node`() =
        kotlinx.coroutines.runBlocking {
            SponsorBlockApi.setNodesForTesting(listOf(prts, mugendai))
            SponsorBlockApi.markNodeSucceededForTesting(mugendai.url)
            assertThat(SponsorBlockApi.orderedNodes().first().url).isEqualTo(mugendai.url)

            SponsorBlockApi.markNodeFailedForTesting(mugendai.url)

            assertThat(SponsorBlockApi.orderedNodes().first().url).isEqualTo(prts.url)
        }
}
