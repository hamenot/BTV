# BTV

<p align="center">      
  <img src="icon.svg" alt="BTV logo" width="96" />      
</p>

<p align="center">      
  **哔哩哔哩（B 站）第三方 Android TV 客户端**      
</p>

<p align="center">      
  [MIT License](./LICENSE) ·      
  [修改日志](./CHANGELOG.md) ·      
  [PRD](./docs/PRD.md) ·      
  [开发规范](./AGENTS.md)      
</p>

---

## 简介

BTV 是基于 [BV](https://github.com/aaa1115910/bv) 重构的哔哩哔哩第三方 Android TV 客户端（前身 newBV），在保留 BV 播放与弹幕体验的基础上重构架构、增强功能。

**相对原版 BV 的主要变化**

- 架构：多 Activity → 单 Activity + Navigation-Compose，根治焦点与状态重建问题
- 依赖注入：Koin → Hilt
- 播放器：Media3，兼容 VOD + Live（不接入 VLC）
- 新增：完整直播、评论、触屏 + 遥控器双模、黑夜 / 白天主题、本地诊断日志
- 作者的话：全程AI许愿式编程，动效和性能优化尽力了。部分影视区的会员档画质（1080P+ / 4K）缺失，采集不到，可能是撞风控，将就着用吧。不知道有没有大手子可以稳定修复

---

## 功能特性

- **首页**：推荐、热门、动态。
- **搜索**：关键字搜索与结果浏览。
- **详情页**：视频 / 影视（PGC）详情，影视含首页横幅（Banner），快捷筛选栏。
- **播放器**：点播（VOD），Animeko TV 风格控制条与弹窗；弹幕、字幕、选集、画质 / 线路切换。
- **互动视频**：支持 Stein Gate 分支选择播放。
- **付费 / 版权拦截**：按官方口径拦截付费与版权受限视频。
- **直播**：完整直播观看，HDR 档位按解码能力过滤，起播降档 / 线路切换提示。
- **评论**：详情页与播放器内评论，楼中楼预览、相对时间、长文展开。
- **账号**：二维码登录、多账户；历史、收藏、稍后再看、追番。
- **设置**：主题、播放、画质、日志查看器等。
- **本地诊断日志**：崩溃 / 手动日志经 Ktor 网页端查看，无需云端。
- **内置更新**：检查更新、下载、安装一体（含安装权限处理）。

---

## 界面预览

> 截图文件位于 [`docs/`](./docs/)，点击图片可查看原图。

| 界面                   |                预览                |
| -------------------- | :------------------------------: |
| **主页**（推荐 / 热门 / 动态） |       ![主页](./docs/主页.png)       |
| **影视区索引**            |     ![影视区索引](./docs/影视区索引.png)     |
| **影视界面与横幅**          |  ![影视界面与横幅](./docs/影视界面与横幅.png)  |
| **影视视频详情页**          |  ![影视视频详情页](./docs/影视视频详情页.png)  |
| **播放界面与控件**          |  ![播放界面与控件](./docs/播放界面与控件.png)  |
| **直播播放界面**           |   ![直播播放界面](./docs/直播播放界面.png)   |
| **互动视频支持**           |   ![互动视频支持](./docs/互动视频支持.png)   |
| **单片付费视频拦截**         | ![单片付费视频拦截](./docs/单片付费视频拦截.png) |

---

## 技术栈

| 项       | 版本                                                              |
| ------- | --------------------------------------------------------------- |
| 语言 / 构建 | Kotlin 2.4.10 / Java 17 · AGP 9.1.1 / Gradle 9.3.1 / KSP 2.3.10 |
| UI      | Jetpack Compose（BOM 2025.06）、Material3、TV Material              |
| 导航 / DI | Navigation-Compose（类型安全）· Hilt                                  |
| 播放器     | Media3 / ExoPlayer 1.8.0（VOD + Live）                            |
| 网络 / 存储 | Ktor 3.1.3 + gRPC-kotlin · Room 2.7.1 / DataStore 1.1.7         |
| 弹幕 / 图片 | akdanmaku 1.0.4（Frost819 fork）· Coil 3.x                        |
| 平台      | minSdk 21 / compileSdk 36 / targetSdk 36                        |

---

## 架构

单 Activity + Navigation-Compose，分层 `UI → ViewModel → Repository → 数据 / 网络`，统一 Hilt 注入。

```
app/           主应用：UI、ViewModel、Navigation
core/          主题、交互模式、日志基础设施、工具
data/          Room、DataStore、Repository 接口
bili-api/      B 站 HTTP 接口封装（已删除代理）
bili-api-grpc/ Protobuf 定义
bili-subtitle/ 字幕解析
player/        播放器引擎抽象 + Media3 实现
danmaku/       弹幕渲染封装
danmaku-engine/ 弹幕引擎
```

---

## 构建

```bash
# 1. 克隆
git clone https://github.com/hamenot/BTV.git
cd BTV

# 2. 配置（local.properties 不提交 git）
cp local.properties.template local.properties

# 3. 构建 Debug
./gradlew assembleDebug
```

- 环境：JDK 17（`JAVA_HOME` 指向 JDK 17）、Android SDK（compileSdk 36）。
- 接口集成测试需 B 站账号凭证，配置于 `local.properties`，详见 [AGENTS.md](./AGENTS.md)。

---

## 文档

| 文档                                                 | 说明        |
| -------------------------------------------------- | --------- |
| [docs/PRD.md](./docs/PRD.md)                       | 产品需求规格    |
| [docs/开发计划.md](./docs/开发计划.md)                     | 阶段任务与验收   |
| [AGENTS.md](./AGENTS.md)                           | 开发规范      |
| [CHANGELOG.md](./CHANGELOG.md)                     | 修改日志与日志规范 |
| [.github/release-notes/](./.github/release-notes/) | 各版本发版摘要   |

---

## 致谢

本项目的实现建立在以下项目之上，在此致谢：

| 项目                                                                            | 说明                                                                                                    |
| ----------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------- |
| [Frost819/newBV](https://github.com/Frost819/newBV)                           | 本项目源自 newBV —— BV 的重构                                                                                 |
| [aaa1115910/bv](https://github.com/aaa1115910/bv)                             | 本项目最上游仓库                                                                                              |
| [cat3399/blbl](https://github.com/cat3399/blbl)                               | 部分实现（弹幕分段加载等）参考 / 移植自该项目                                                                              |
| [KwaiAppTeam/AkDanmaku](https://github.com/KwaiAppTeam/AkDanmaku)             | 弹幕渲染引擎（快手开源，MIT；经 [Frost819 fork](https://github.com/Frost819/AkDanmaku) 1.0.4 收编进 `danmaku-engine/`） |
| [hanydd/BilibiliSponsorBlock](https://github.com/hanydd/BilibiliSponsorBlock) | 小电视空降助手（空降片段数据与跳过逻辑的原始实现）                                                                             |
| [BilibiliSponsorBlock/plugin](https://github.com/BilibiliSponsorBlock/plugin) | 空降助手社区续作，当前片段数据的来源                                                                                    |

---

## 许可证与免责声明

- 基于 [BV](https://github.com/aaa1115910/bv) 重构，遵循 **MIT License**，详见 [LICENSE](./LICENSE)。
- **免责声明**：BTV 为个人学习 / 研究用途的第三方客户端，**不支持在中国大陆地区内使用**；如有相关需求请使用哔哩哔哩官方客户端。本项目与哔哩哔哩官方无任何关联。

---

<p align="center">Made with ❤️ for Android TV · BTV</p>
