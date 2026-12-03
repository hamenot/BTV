package dev.frost819.newbv.biliapi.repositories

import bilibili.app.playerunite.v1.PlayerGrpcKt
import bilibili.app.playerunite.v1.playViewUniteReq
import bilibili.community.service.dm.v1.DMGrpcKt
import bilibili.community.service.dm.v1.dmSegMobileReq
import bilibili.community.service.dm.v1.dmViewReq
import bilibili.pgc.gateway.player.v2.playViewReq
import bilibili.playershared.videoVod
import dev.frost819.newbv.biliapi.entity.ApiType
import dev.frost819.newbv.biliapi.entity.CodeType
import dev.frost819.newbv.biliapi.entity.PlayData
import dev.frost819.newbv.biliapi.entity.SubtitleLoginRequiredException
import dev.frost819.newbv.biliapi.entity.danmaku.DanmakuMask
import dev.frost819.newbv.biliapi.entity.danmaku.DanmakuMaskType
import dev.frost819.newbv.biliapi.entity.danmaku.DanmakuMeta
import dev.frost819.newbv.biliapi.entity.danmaku.toDanmakuMeta
import dev.frost819.newbv.biliapi.entity.video.HeartbeatVideoType
import dev.frost819.newbv.biliapi.entity.video.Subtitle
import dev.frost819.newbv.biliapi.entity.video.VideoShot
import dev.frost819.newbv.biliapi.grpc.utils.handleGrpcException
import dev.frost819.newbv.biliapi.http.BiliHttpApi
import dev.frost819.newbv.biliapi.http.entity.danmaku.DanmakuData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withContext
import bilibili.pgc.gateway.player.v2.PlayURLGrpcKt as PgcPlayURLGrpcKt

class VideoPlayRepository(
    private val authRepository: AuthRepository,
    private val channelRepository: ChannelRepository,
) {
    private val playerStub
        get() =
            runCatching {
                PlayerGrpcKt.PlayerCoroutineStub(channelRepository.requireDefaultChannel())
            }.getOrNull()
    private val pgcPlayUrlStub
        get() =
            runCatching {
                PgcPlayURLGrpcKt.PlayURLCoroutineStub(channelRepository.requireDefaultChannel())
            }.getOrNull()
    private val danmakuStub
        get() =
            runCatching {
                DMGrpcKt.DMCoroutineStub(channelRepository.requireDefaultChannel())
            }.getOrNull()

    suspend fun getPlayData(
        aid: Long,
        cid: Long,
        preferApiType: ApiType,
    ): PlayData =
        when (preferApiType) {
            ApiType.Web -> {
                val playUrlData =
                    BiliHttpApi
                        .getVideoPlayUrl(
                            av = aid,
                            cid = cid,
                            fnval = 4048,
                            qn = 127,
                            fnver = 0,
                            fourk = 1,
                        ).getResponseData()
                PlayData.fromPlayUrlData(playUrlData)
            }

            ApiType.App -> {
                withContext(Dispatchers.IO) {
                    val codecTypes =
                        listOf(
                            CodeType.Code264,
                            CodeType.Code265,
                            CodeType.CodeAv1,
                        )
                    val replies =
                        codecTypes
                            .map { codecType ->
                                async {
                                    val playUniteReply =
                                        runCatching {
                                            playerStub?.playViewUnite(
                                                playViewUniteReq {
                                                    vod =
                                                        videoVod {
                                                            this.aid = aid
                                                            this.cid = cid
                                                            fnval = 4048
                                                            qn = 127
                                                            fnver = 0
                                                            fourk = true
                                                            forceHost = 2
                                                            preferCodecType = codecType.toPlayerSharedCodeType()
                                                        }
                                                },
                                            ) ?: throw IllegalStateException("Player stub is not initialized")
                                        }.onFailure {
                                            // dont throw
                                            runCatching { handleGrpcException(it) }
                                                .onFailure {
                                                    println(
                                                        "get play data failed: " +
                                                            "[aid=$aid, cid=$cid, codec=$codecType, api=$preferApiType]",
                                                    )
                                                    it.printStackTrace()
                                                }
                                        }.getOrNull()
                                    playUniteReply
                                }
                            }.awaitAll()
                    val result =
                        replies
                            .map {
                                it?.let { PlayData.fromPlayViewUniteReply(it) }
                            }.reduce { acc, playData ->
                                acc?.let { playData?.let { acc + playData } ?: acc } ?: playData
                            } ?: throw IllegalStateException("All codec types are failed to get play data")
                    result
                }
            }
        }

    suspend fun getPgcPlayData(
        aid: Long?,
        cid: Long?,
        epid: Int,
        preferCodec: CodeType = CodeType.NoCode,
        preferApiType: ApiType,
    ): PlayData {
        println(
            "get pgc play data: " +
                "[aid=$aid, cid=$cid, epid=$epid, preferCodec=$preferCodec, preferApiType=$preferApiType]",
        )
        return when (preferApiType) {
            ApiType.Web -> {
                val playUrlData =
                    BiliHttpApi
                        .getPgcVideoPlayUrlV2(
                            av = aid,
                            cid = cid,
                            epid = epid,
                            fnval = 4048,
                            // 网页端同款行为：qn=0 由服务端按账号权限下发最高可用档。
                            // 硬编码 127（8K 大会员档）时，会员/付费影片对非会员账号
                            // 会直接返回 -404「啥都木有」（UGC 接口会自动降级，v2 不会）。
                            qn = 0,
                            fnver = 0,
                            fourk = 1,
                        ).getResponseData()

                PlayData.fromPlayUrlV2Data(playUrlData)
            }

            ApiType.App -> {
                withContext(Dispatchers.IO) {
                    val codecTypes =
                        listOf(
                            CodeType.Code264,
                            CodeType.Code265,
                            CodeType.CodeAv1,
                        )
                    val replies =
                        codecTypes
                            .map { codecType ->
                                val req =
                                    playViewReq {
                                        this.epid = epid.toLong()
                                        cid?.let { this.cid = it }
                                        // 与 Web 分支同理：qn=0 交给服务端按账号权限下发，
                                        // 避免 127（会员档）在非会员账号上触发 -404
                                        qn = 0
                                        fnver = 0
                                        fnval = 4048
                                        fourk = true
                                        forceHost = 0
                                        download = 0
                                        preferCodecType = codecType.toPgcPlayUrlCodeType()
                                    }
                                async {
                                    val playReply =
                                        runCatching {
                                            pgcPlayUrlStub?.playView(req)
                                                ?: throw IllegalStateException("Pgc play url stub is not initialized")
                                        }.onFailure {
                                            // dont throw
                                            runCatching { handleGrpcException(it) }
                                                .onFailure {
                                                    println(
                                                        "get pgc play data failed: " +
                                                            "[aid=$aid, cid=$cid, epid=$epid, codec=$codecType]",
                                                    )
                                                    it.printStackTrace()
                                                }
                                        }.getOrNull()
                                    playReply
                                }
                            }.awaitAll()
                    val result =
                        replies
                            .map {
                                it?.let { PlayData.fromPgcPlayViewReply(it) }
                            }.reduce { acc, playData ->
                                acc?.let { playData?.let { acc + playData } ?: acc } ?: playData
                            } ?: throw IllegalStateException("All codec types are failed to get play data")
                    result
                }
            }
        }
    }

    /**
     * 获取字幕列表（含 AI 字幕）。
     *
     * 数据源取舍：AI 字幕（`ai-zh` / `ai-en` …）与人工字幕混排在网页播放器的
     * `/x/player/wbi/v2` 响应里，且必须带登录 Cookie 才下发；App gRPC `DM.DmView`
     * 在部分场景只回人工字幕。两条链路不一致时以字面"能看见"的网页播放器为准，
     * 因此固定先走 Web，App 模式仅在 Web 失败或为空时回退 gRPC。
     *
     * 与 [getDanmakuMeta] 同样的取舍：宁可多一次请求，也要和网页端看到一致的列表。
     *
     * @param aid 稿件 avid
     * @param cid 视频 CID
     * @param preferApiType 接口类型，仅决定失败时的兜底顺序
     * @return 字幕轨道列表，可能为空（视频确实没有字幕）
     * @throws SubtitleLoginRequiredException 未登录导致 AI 字幕被隐藏
     */
    suspend fun getSubtitle(
        aid: Long,
        cid: Long,
        preferApiType: ApiType,
    ): List<Subtitle> {
        val webSubtitles =
            runCatching { getWebSubtitle(aid = aid, cid = cid) }
                .onFailure {
                    println("get web subtitle failed: [aid=$aid, cid=$cid, error=${it.message}]")
                }
        webSubtitles.getOrNull()?.takeIf { it.isNotEmpty() }?.let { return it }

        if (preferApiType == ApiType.Web) {
            // Web 是权威源：失败上报错，未登录上报"需要登录"，不要把两种情况混成空列表
            return webSubtitles.getOrElse { throw it }
        }

        val appSubtitles = getAppSubtitle(aid = aid, cid = cid)
        if (appSubtitles.isNotEmpty()) return appSubtitles
        // App 也是空：若 Web 明确是未登录导致，保留可诊断的异常
        webSubtitles.exceptionOrNull()?.let { throw it }
        return emptyList()
    }

    /**
     * 通过网页播放器接口获取字幕列表。
     *
     * @throws SubtitleLoginRequiredException 列表为空且服务端标记需要登录
     */
    private suspend fun getWebSubtitle(
        aid: Long,
        cid: Long,
    ): List<Subtitle> {
        val response =
            BiliHttpApi
                .getVideoSubtitleInfo(
                    avid = aid,
                    cid = cid,
                ).getResponseData()
        val subtitles =
            response.subtitles
                .map { Subtitle.fromSubtitleItem(it) }
                // 空地址轨道（限流降级时会下发）无法播放，直接丢弃
                .filter { it.url.isNotBlank() }
        println(
            "get subtitle: [aid=$aid, cid=$cid, needLogin=${response.needLoginSubtitle}, " +
                "raw=${response.subtitles.size}, usable=${subtitles.size}, " +
                "langs=${subtitles.joinToString(",") { it.lang }}]",
        )
        if (subtitles.isEmpty() && response.needLoginSubtitle) {
            throw SubtitleLoginRequiredException()
        }
        return subtitles
    }

    /**
     * 通过 App gRPC `DM.DmView` 获取字幕列表。
     *
     * stub 未初始化（未配置频道）时返回空列表，由调用方决定兜底。
     */
    private suspend fun getAppSubtitle(
        aid: Long,
        cid: Long,
    ): List<Subtitle> {
        val dmViewReply =
            runCatching {
                danmakuStub?.dmView(
                    dmViewReq {
                        pid = aid
                        oid = cid
                        type = 1
                    },
                )
            }.onFailure { handleGrpcException(it) }.getOrNull()
        return dmViewReply
            ?.subtitle
            ?.subtitlesList
            ?.map { Subtitle.fromSubtitleItem(it) }
            ?.filter { it.url.isNotBlank() }
            ?: emptyList()
    }

    suspend fun sendHeartbeat(
        aid: Long,
        cid: Long,
        time: Int,
        type: HeartbeatVideoType = HeartbeatVideoType.Video,
        subType: Int? = null,
        epid: Int? = null,
        seasonId: Int? = null,
        preferApiType: ApiType,
    ) {
        val result =
            when (preferApiType) {
                ApiType.Web ->
                    BiliHttpApi.sendHeartbeat(
                        avid = aid,
                        cid = cid,
                        playedTime = time,
                        type = type.value,
                        subType = subType,
                        epid = epid,
                        sid = seasonId,
                        csrf = authRepository.biliJct,
                    )

                ApiType.App ->
                    BiliHttpApi.sendHeartbeatApp(
                        avid = aid,
                        cid = cid,
                        playedTime = time,
                        type = type.value,
                        subType = subType,
                        epid = epid,
                        sid = seasonId,
                        mid = authRepository.mid,
                        accessKey = authRepository.accessToken,
                    )
            }
        println("send heartbeat result: $result")
    }

    /**
     * 获取弹幕元数据（分段配置）。
     *
     * 固定走 Web dm/view 通道：App gRPC 的 DmViewReply 不含 dmSge 字段，
     * 且该接口未登录可用，单一数据源最简（参考 blbl 项目做法）。
     *
     * @param aid 视频 AV 号
     * @param cid 视频 CID
     * @return 弹幕元数据（分段大小、分段总数、弹幕是否关闭）
     * @throws Exception 网络失败或响应解析失败时抛出，由调用方决定兜底策略
     */
    suspend fun getDanmakuMeta(
        aid: Long,
        cid: Long,
    ): DanmakuMeta = BiliHttpApi.getDanmakuView(cid = cid, avid = aid).toDanmakuMeta()

    /**
     * 获取指定 6 分钟分段的弹幕。
     *
     * @param aid 视频 AV 号
     * @param cid 视频 CID
     * @param segmentIndex 从 1 开始的分段索引
     * @param preferApiType 优先使用的接口类型
     * @return 该分段的弹幕列表
     */
    suspend fun getDanmakuSegment(
        aid: Long,
        cid: Long,
        segmentIndex: Int,
        preferApiType: ApiType,
    ): List<DanmakuData> =
        when (preferApiType) {
            ApiType.Web ->
                BiliHttpApi.getDanmakuSeg(
                    cid = cid,
                    avid = aid,
                    segmentIndex = segmentIndex,
                )

            ApiType.App ->
                withContext(Dispatchers.IO) {
                    val reply =
                        runCatching {
                            danmakuStub?.dmSegMobile(
                                dmSegMobileReq {
                                    pid = aid
                                    oid = cid
                                    type = 1
                                    this.segmentIndex = segmentIndex.toLong()
                                },
                            ) ?: throw IllegalStateException("Danmaku stub is not initialized")
                        }.onFailure { handleGrpcException(it) }.getOrThrow()
                    reply.elemsList.map { DanmakuData.fromDanmakuElem(it) }
                }
        }

    suspend fun getDanmakuMask(
        aid: Long,
        cid: Long,
        preferApiType: ApiType,
    ): DanmakuMask? {
        val danmakuMaskUrl =
            when (preferApiType) {
                ApiType.Web -> {
                    val response =
                        BiliHttpApi
                            .getVideoMoreInfo(
                                avid = aid,
                                cid = cid,
                            ).getResponseData()
                    response.dmMask?.maskUrl
                }

                ApiType.App -> {
                    val dmViewReply =
                        runCatching {
                            danmakuStub?.dmView(
                                dmViewReq {
                                    pid = aid
                                    oid = cid
                                    type = 1
                                },
                            )
                        }.onFailure { handleGrpcException(it) }.getOrThrow()
                    dmViewReply?.mask?.maskUrl
                }
            } ?: return null

        val maskUrl =
            when (preferApiType) {
                ApiType.Web -> danmakuMaskUrl.replace("mobmask", "webmask")
                ApiType.App -> danmakuMaskUrl.replace("webmask", "mobmask")
            }
        val danmakuMaskType =
            when (preferApiType) {
                ApiType.Web -> DanmakuMaskType.WebMask
                ApiType.App -> DanmakuMaskType.MobMask
            }
        // 蒙版流是阻塞式 InputStream，且解析要按段做 gzip 解压（纯 CPU + 阻塞读），
        // 统一切到 IO 线程，保证调用方可在主线程安全调用而不卡 UI
        return withContext(Dispatchers.IO) {
            // 直接拿流，不缓冲到 ByteArray
            val maskStream = BiliHttpApi.downloadAsStream(maskUrl)
            DanmakuMask.fromStream(maskStream, danmakuMaskType)
        }
    }

    suspend fun getVideoShot(
        aid: Long,
        cid: Long,
        preferApiType: ApiType,
    ): VideoShot? {
        val videoShortResponse =
            when (preferApiType) {
                ApiType.Web -> BiliHttpApi.getWebVideoShot(aid = aid, cid = cid)
                ApiType.App -> BiliHttpApi.getAppVideoShot(aid = aid, cid = cid)
            }
        val videoShot = VideoShot.fromVideoShot(videoShortResponse.getResponseData())
        return videoShot
    }
}
