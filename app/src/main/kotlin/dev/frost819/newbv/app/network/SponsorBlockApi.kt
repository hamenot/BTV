package dev.frost819.newbv.app.network

import dev.frost819.newbv.app.entity.player.SponsorBlockSegmentDto
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.BrowserUserAgent
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.compression.ContentEncoding
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.timeout
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * 空降助手（BilibiliSponsorBlock）社区服务端 API 封装。
 *
 * 数据全部来自网友标注，服务端为 SponsorBlock 兼容实现：
 * `GET {node}/api/skipSegments?videoID={BV号}&cid={分P CID}` 返回该视频的片段列表。
 * 传 `cid` 时服务端只回该分 P 的片段；客户端仍按 `cid` 二次过滤——各镜像实现不完全一致，
 * 且 `cid` 为 `"0"` / 空表示整支视频通用。
 *
 * ## 数据源
 *
 * 原作者仓库已删除，社区 fork 接手维护：<https://github.com/BilibiliSponsorBlock/plugin>。
 * 节点列表由该 fork 的社区目录下发：
 * <https://nkbe.top/bilisponsorblock/servers.v4.json>（schemaVersion 4），格式与
 * <https://github.com/BilibiliSponsorBlock/server_list> 的 `data/servers.json` 一致。
 *
 * 目录里的节点分 `primary`（官方读写信源）与 `mirror`（社区镜像）。本实现按
 * 「上次成功的节点 → primary → mirror」顺序逐个尝试，任一节点成功即返回。
 * 单节点片段请求超时 6 秒（对齐 fork 插件的 `hashRequestTimeoutMs`），失败节点进入
 * 15 分钟冷却（对齐其 `backoffMs` 首档），避免每次播放都先等一遍挂掉的节点。
 *
 * 目录拉取失败、为空或字段缺失时回退到 [fallbackNodes]（同目录的写死快照），
 * 保证目录站不可用时仍能取到数据。
 *
 * 只读查询，不上报任何用户数据；请求不携带 B 站登录态。
 */
object SponsorBlockApi {
    /** 社区节点目录（fork 维护，节点增删只需等目录更新，无需发版）。 */
    private const val CATALOG_URL = "https://nkbe.top/bilisponsorblock/servers.v4.json"

    /** 目录缓存时长：节点变更不频繁，避免每次播放都请求目录。 */
    private const val CATALOG_TTL_MS = 6 * 60 * 60 * 1000L

    /** 目录拉取失败后的重试间隔：短一些，避免一次抖动就长期使用回退清单。 */
    private const val CATALOG_RETRY_MS = 10 * 60 * 1000L

    /** 连接超时。 */
    private const val CONNECT_TIMEOUT_SECONDS = 10L

    /** 单节点片段请求超时：与 fork 插件 `hashRequestTimeoutMs`（6000ms）对齐。 */
    private const val SEGMENT_TIMEOUT_MS = 6_000L

    /** 目录请求超时：与 fork 插件 `SERVER_IMPORT_TIMEOUT_MS`（10s）对齐。 */
    private const val CATALOG_TIMEOUT_MS = 10_000L

    /** 节点失败冷却时长：与 fork 插件 `backoffMs` 首档（15 分钟）对齐。 */
    private const val NODE_COOLDOWN_MS = 15 * 60 * 1000L

    private val json =
        Json {
            coerceInputValues = true
            ignoreUnknownKeys = true
            isLenient = true
        }

    private val client: HttpClient =
        HttpClient(OkHttp) {
            BrowserUserAgent()
            install(ContentNegotiation) {
                json(json)
            }
            install(ContentEncoding) {
                deflate(1.0f)
                gzip(0.9f)
            }
            install(HttpTimeout) {
                connectTimeoutMillis = TimeUnit.SECONDS.toMillis(CONNECT_TIMEOUT_SECONDS)
                // 请求级超时在调用处各自覆盖（目录 10s / 片段 6s）。
                requestTimeoutMillis = CATALOG_TIMEOUT_MS
            }
        }

    /** 目录缓存；按 [cachedAtMs] + [cachedTtlMs] 判断是否过期。 */
    @Volatile private var cachedNodes: List<SponsorBlockNode>? = null

    @Volatile private var cachedAtMs: Long = 0L

    @Volatile private var cachedTtlMs: Long = CATALOG_TTL_MS

    /** 上次成功返回数据的节点地址，下次优先尝试，避免总是先等一遍慢节点。 */
    @Volatile private var preferredNodeUrl: String? = null

    /** 节点 → 冷却截止时间戳（毫秒）。 */
    private val cooldownUntil = ConcurrentHashMap<String, Long>()

    /**
     * 节点目录快照（抓取于 2026-12-07，schemaVersion 4）。
     *
     * 仅在目录拉取失败时使用；顺序即尝试顺序——官方 primary 在前，镜像按社区推荐顺序。
     */
    private fun fallbackNodes(): List<SponsorBlockNode> =
        listOf(
            SponsorBlockNode("https://bsb.prts.cc", primary = true),
            SponsorBlockNode("https://bsb.mugendaimewtype.com", primary = true),
            SponsorBlockNode("https://120-25-171-215.sslip.io", primary = false),
            SponsorBlockNode("https://bsb.958008.xyz", primary = false),
            SponsorBlockNode("https://bsb.nekoha149.dpdns.org", primary = false),
            SponsorBlockNode("https://bsb.yqu.moe", primary = false),
            SponsorBlockNode("https://bsb.9612306.xyz", primary = false),
            SponsorBlockNode("https://eo.bsb.9612306.xyz", primary = false),
            SponsorBlockNode("https://bsb.nkbe.top", primary = false),
        )

    /**
     * 查询指定视频指定分 P 的空降片段。
     *
     * @param bvid 视频 BV 号。
     * @param cid 当前分 P 的 CID；`<= 0` 时不带 `cid` 参数（拉全部分 P，由调用方自行过滤）。
     * @return 片段列表；服务端无片段（空数组）或 404 时返回空列表。
     * @throws Exception 全部节点都不可用时抛出最后一个节点的异常，由调用方捕获降级。
     */
    suspend fun getSegments(
        bvid: String,
        cid: Long = 0L,
    ): List<SponsorBlockSegmentDto> {
        var lastError: Exception? = null
        for (node in orderedNodes()) {
            try {
                val segments = fetchSegments(node, bvid, cid)
                onNodeSuccess(node)
                return segments
            } catch (e: CancellationException) {
                // 播放器切集/退出会取消请求，不能当成节点故障记账。
                throw e
            } catch (e: Exception) {
                onNodeFailure(node)
                lastError = e
            }
        }
        throw lastError ?: IllegalStateException("SponsorBlock: no available node")
    }

    /**
     * 拉取单个节点的片段。
     *
     * 404 是旧版服务端「无数据」的表示，直接返回空列表；2xx 的空白响应体同样按无数据处理。
     */
    private suspend fun fetchSegments(
        node: SponsorBlockNode,
        bvid: String,
        cid: Long,
    ): List<SponsorBlockSegmentDto> {
        val response =
            client.get("${node.url}/api/skipSegments") {
                parameter("videoID", bvid)
                if (cid > 0L) parameter("cid", cid)
                timeout { requestTimeoutMillis = SEGMENT_TIMEOUT_MS }
            }
        if (response.status.value == 404) return emptyList()
        if (!response.status.isSuccess()) {
            throw IllegalStateException("SponsorBlock node ${node.url} returned ${response.status.value}")
        }
        val text = response.bodyAsText()
        if (text.isBlank()) return emptyList()
        return json.decodeFromString<List<SponsorBlockSegmentDto>>(text)
    }

    /**
     * 计算本次请求的节点尝试顺序。
     *
     * 顺序为「上次成功节点 → primary → mirror」，排除处于冷却期的节点；
     * 若全部节点都在冷却（冷却期间集中重试），则退化为按原顺序全试一遍，
     * 避免「所有节点都记着旧失败」导致永远查不到数据。
     *
     * @param nowMs 当前时间戳（毫秒），测试可注入。
     */
    internal suspend fun orderedNodes(nowMs: Long = System.currentTimeMillis()): List<SponsorBlockNode> {
        val all = currentNodes()
        val alive = all.filter { (cooldownUntil[it.url] ?: 0L) <= nowMs }
        val pool = alive.ifEmpty { all }
        val preferred = preferredNodeUrl
        return pool.sortedWith(
            compareBy(
                { if (it.url == preferred) 0 else 1 },
                { if (it.primary) 0 else 1 },
            ),
        )
    }

    /** 取当前节点清单（带目录缓存，目录不可用时用回退快照）。 */
    private suspend fun currentNodes(): List<SponsorBlockNode> {
        val cache = cachedNodes
        if (cache != null && System.currentTimeMillis() - cachedAtMs < cachedTtlMs) return cache
        return refreshCatalog() ?: fallbackNodes()
    }

    /**
     * 尝试拉取社区目录并解析。
     *
     * 成功时缓存 6 小时；失败时把回退清单缓存 10 分钟，避免每次播放都请求一遍挂掉的目录站。
     *
     * @return 解析出的节点列表；失败或目录为空时返回 null。
     */
    private suspend fun refreshCatalog(): List<SponsorBlockNode>? {
        val parsed =
            try {
                val text =
                    client
                        .get(CATALOG_URL) {
                            timeout { requestTimeoutMillis = CATALOG_TIMEOUT_MS }
                        }.bodyAsText()
                parseCatalog(text)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
        val expired = parsed.isNullOrEmpty()
        cachedNodes = if (expired) fallbackNodes() else parsed
        cachedAtMs = System.currentTimeMillis()
        cachedTtlMs = if (expired) CATALOG_RETRY_MS else CATALOG_TTL_MS
        return if (expired) null else parsed
    }

    /**
     * 解析社区目录 JSON。
     *
     * 兼容 `{"servers":[...]}`（官方 schema）、`{"nodes":[...]}`、`{"data":{"servers":[...]}}`
     * 与顶层数组四种形态；每项只取 `url` 与 `role`（`primary` / `mirror`），
     * 地址非 http(s) 或字段缺失的条目跳过。
     *
     * @param text 目录 JSON 文本。
     * @return 去重后的节点列表（primary 在前）；解析失败或无可识别节点时返回空列表。
     */
    internal fun parseCatalog(text: String): List<SponsorBlockNode> {
        val root: JsonElement = runCatching { json.parseToJsonElement(text) }.getOrNull() ?: return emptyList()
        val raw: JsonArray =
            when (root) {
                is JsonArray -> root
                is JsonObject -> {
                    (root["servers"] as? JsonArray)
                        ?: (root["nodes"] as? JsonArray)
                        ?: ((root["data"] as? JsonObject)?.get("servers") as? JsonArray)
                }
                else -> null
            } ?: return emptyList()

        val nodes =
            raw.mapNotNull { element ->
                val obj = element as? JsonObject ?: return@mapNotNull null
                val url = (obj["url"] as? JsonPrimitive)?.content?.trim()?.trimEnd('/')
                if (url.isNullOrEmpty()) return@mapNotNull null
                if (!url.startsWith("https://") && !url.startsWith("http://")) return@mapNotNull null
                val role = (obj["role"] as? JsonPrimitive)?.content.orEmpty()
                SponsorBlockNode(url, primary = role.equals("primary", ignoreCase = true))
            }
        // 同一地址若既被标 primary 又被标 mirror，以 primary 为准。
        val deduped =
            nodes
                .groupBy { it.url }
                .map { (_, group) -> group.firstOrNull { it.primary } ?: group.first() }
        return deduped.sortedBy { if (it.primary) 0 else 1 }
    }

    /** 记录节点成功：设为优先节点并清除其冷却。 */
    private fun onNodeSuccess(node: SponsorBlockNode) {
        preferredNodeUrl = node.url
        cooldownUntil.remove(node.url)
    }

    /** 记录节点失败：进入冷却期，并取消它的优先地位。 */
    private fun onNodeFailure(node: SponsorBlockNode) {
        cooldownUntil[node.url] = System.currentTimeMillis() + NODE_COOLDOWN_MS
        if (preferredNodeUrl == node.url) preferredNodeUrl = null
    }

    /** 服务端节点。 */
    internal data class SponsorBlockNode(
        /** 基础地址，不带结尾斜杠。 */
        val url: String,
        /** 是否官方 primary 节点（官方读写信源，优先级高于镜像）。 */
        val primary: Boolean,
    )

    /** 测试用：清空节点缓存、冷却与优先节点记忆。 */
    internal fun resetForTesting() {
        cachedNodes = null
        cachedAtMs = 0L
        cachedTtlMs = CATALOG_TTL_MS
        preferredNodeUrl = null
        cooldownUntil.clear()
    }

    /** 测试用：注入节点清单（避免测试依赖真实目录站）。 */
    internal fun setNodesForTesting(nodes: List<SponsorBlockNode>) {
        cachedNodes = nodes
        cachedAtMs = System.currentTimeMillis()
        cachedTtlMs = Long.MAX_VALUE
    }

    /** 测试用：标记某节点进入冷却。 */
    internal fun markNodeFailedForTesting(
        url: String,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        cooldownUntil[url] = nowMs + NODE_COOLDOWN_MS
        if (preferredNodeUrl == url) preferredNodeUrl = null
    }

    /** 测试用：标记某节点已成功（成为优先节点）。 */
    internal fun markNodeSucceededForTesting(url: String) {
        preferredNodeUrl = url
        cooldownUntil.remove(url)
    }
}
