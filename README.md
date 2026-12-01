# 🎬 catdock

基于 N_m3u8DL-RE 的 Docker 容器下载工具：通过猫抓浏览器插件一键推送或网页控制台手动提交，把嗅探到的 m3u8 / 直链视频下载到容器所在主机。内置多用户隔离（每用户独立目录、过滤规则与按用户并发排队）、m3u8 边下边看预览、断点续传与重启自动恢复，以及用户 / 管理两套网页控制台（八套主题色板 × 亮暗模式、顶栏状态灯聊天室）。

## ✨ 功能特性

**部署与运行**

- 🐳 轻量 Debian 镜像、非 root 用户运行；`host` 网络 + dual-stack 监听，直接取得客户端真实 IPv4/IPv6（避免 bridge NAT 把所有连接记成网关 IP 而误封宿主入口）
- 💾 配置、用户数据、缓存与成品持久化到宿主机四个挂载卷，重建容器不丢数据；默认 SQLite（`config/data.db`，零依赖），设 `DATABASE_URL=mysql://…` 切换 MySQL（切换视为全新部署，不自动迁移）
- 🏷️ 版本号遵循 PEP440 且分两条独立轨：网页以 `web/VERSION` 单行文本为唯一来源（`YY.MM.DD[{a|b|rc}N][.postN]`），Android 以 `Android/VERSION` 为唯一来源（`X.Y.Z[{a|b|rc}N][.postN]`，`versionName` 取原文、`versionCode` 自动推导）；banner、管理端顶栏、「服务信息」卡片、`GET /{prefix}/config` 展示同一网页版本号（登录页不显示版本号）
- ⏱️ 启动前自动等待网络就绪；30 秒请求超时；SIGTERM/SIGINT 优雅关闭；日志统一北京时间；启动时清空各用户 `failure.log` 以允许重试此前失败的 URL

**接入与认证**

- 🔌 猫抓浏览器插件「数据发送」直连 `POST /{prefix}/download`，也提供完整 HTTP API（下载、任务查询、用户与封禁管理）
- 🔒 `URL_PREFIX` 为必填路径前缀（如 `/qj52lajx`），未带前缀一律 404；除三个网页、`favicon.ico`、`/health` 外全部接口需认证
- 🎫 两层认证（`AUTH_KEY` + 用户名/密码）换取 2 小时 Bearer 令牌，凭证不经 URL 查询参数传递；POST 接口兼容请求体凭证供第三方调用；`AUTH_KEY` 存于 admin_config.json，首启自动随机生成，管理网页热更新即时生效（无需重启容器）
- 🔄 令牌吊销与自续期：退出吊销当前令牌；改密码 / 删用户 / 禁用用户 / 更换 `AUTH_KEY` 会让相关令牌全端立即失效；令牌剩余时间少于 30 分钟时自动签发新令牌，通过 `X-New-Token` 响应头返回，前端自动检测并更新存储
- 👥 多用户隔离：任务列表按登录用户过滤，配置/日志/缓存/成品分别存 `user/<用户名>`、`temp/<用户名>`、`downloads/<用户名>`；改密（旧密码 1 遍 + 新密码 2 遍）、跨角色「切换用户」、禁用/解禁均可在网页完成，管理员账户改密与删除走容器内 `adminctl`
- 🚫 分级封禁：`AUTH_KEY` 错误/用户不存在按 **IP** 计数（10 分钟 10 次 → 临时封 30 分钟 → 再犯永久，仅 `banip del` 可解）；密码错误按**账号**计数（10 分钟 5 次 → 锁定 30 分钟，到期自动解锁）；账号被禁导致的 403 不计入封禁，不会误封同 NAT 的正常用户
- 🗂️ 配置分层：系统级开关全走 docker-compose 环境变量（保证生产访问地址恒定），管理员热配置走 admin_config.json（不入 git），输出格式为逐任务参数，三者相互独立

**下载能力**

- 🎬 完整下载参数：`referer` / `cookie` / `user-agent` / 逐任务输出格式（mp4/mkv，默认 mp4，网页下拉或请求体 `format`）
- 📹 m3u8 走 N_m3u8DL-RE 0.6.0-beta（static-pie 单文件，进度读取采用固定块解析），直链（mp4/mkv/ts/flv/f4v/avi/webm/mov/wmv）走 curl `-L -C -` 断点续传；`.f4v` 下载后直接改名 `.mp4`（FLV 封装则 ffmpeg 无损转封装，失败兜底 `.flv`）；请求头统一走 `-H`（`Referer:` / `Cookie:` / `User-Agent:`）
- 🧩 暂存区与原子发布：合并后的 `.ts` 与转封装中间文件落在缓存目录 `temp/<用户名>/.staging/<任务名>/`（不在下载目录内），完成校验后以 `os.replace` 原子改名到 `downloads/<用户名>/`；直链下载同样先写 `<成品名>.part`、达标后再原子改名。成品路径下只有「没有成品」或「完整成品」两种状态，文件管理器 / 同步工具 / 外部媒体库不会拷走半成品（缓存与下载目录跨文件系统时暂存区自动回落到下载目录，仍保证同一文件系统内改名）
- 🔎 无扩展名链接自动探测（64KB 轻量请求，按内容魔数 → `Content-Disposition` → `Content-Type` 判定类型）；返回 JSON 调度响应的链接自动解析真实 CDN 地址（经 SSRF 校验，最多 3 跳、不占重试次数）
- 🏷️ 超长任务名自动截断：任务名超过 245 字节（255 字节目录项上限为 `.part` 等后缀预留 10 字节）时按 UTF-8 字节截断且不切断多字节字符，避免暂存区半成品文件名触发 `ENAMETOOLONG` 让任务直接失败
- ▶️ m3u8 边下边看：`running` / `paused` 任务可直接播放已落盘缓存分片，播放列表由服务端实时扫描动态生成、轮询追加新分片，关闭后可从断点续看；仅支持 TS 分片，fMP4 提示暂不支持
- 🛡️ 断点续传与自动恢复：任务按用户写入 `user/<用户名>/tasks.json`，容器重启后未完成任务自动恢复、分片与断点保留续传，网络中断自动重试（指数退避）
- 🔁 重复下载防护（按用户隔离，查下载历史 / 在途任务 / 已存在成品）；同视频模式（`SAME_VIDEO_BY_FILENAME`）按文件名聚合多链接轮流调度，5 个失败回合后放弃
- 📊 并发控制：**每用户**最多 20 个任务同时下载（`MAX_CONCURRENT_TASKS`），超出进入该用户自己的 FIFO 队列（不限长度，完成即补位，可在网页一键置顶）；跨用户公平调度，另设全局安全上限 `MAX_TOTAL_RUNNING`（默认 50）

**网页控制台**

- 🖥️ 三个零依赖单文件网页：登录 `/login.html`、下载控制台 `/user.html`、管理控制台 `/admin.html`，旧地址 302 跳转；登录后按角色自动跳转；页面为纯静态外壳（不含敏感信息），数据操作一律携带 Bearer 令牌调 API
- 🎨 三页共用 `shared.css` / `shared.js`；控制台两页的八套主题色板（极简扁平 / 瑞士国际主义 / 极光玻璃 / 粘土拟态 / 新拟态 / 像素游戏 / 复古风 / 粗野主义）每会话首次访问随机、可手动循环切换，亮/暗双模式长期记忆；每套主题有专属标题字体、装饰线、背景纹理、进度条与按钮手感，切换只改令牌与装饰、不产生布局位移；版本号左侧星星可把当前色板设为**账号默认**（用户存 `user/<用户名>/theme_prefs.json`，管理员存 `config/theme_admin.json`，跨设备生效，再点恢复随机）；登录页固定极光玻璃深色外观，不参与主题/亮暗切换
- 📱 移动端适配：顶栏精简、触控目标加大、卡片紧凑化、详情底部弹出
- 💬 顶栏状态灯兼作聊天室入口：与所有登录用户（含管理员）共用频道，有新消息时变蓝（与服务异常红灯区分），已读状态跨刷新保留；消息 id 持久化在存档行内（与文件行号解耦，外部清理/重建存档后 id 仍单调递增，不会让清理水位失准）；支持按账号清除水位与导出最近 7 天存档（`config/chatlog/YYYY-MM-DD.log` 按天分文件）
- 🛠️ 管理控制台：用户管理（增删改密、禁用/解禁、添加管理员）、IP 封禁管理、AUTH_KEY 随机热更新、全局过滤模板编辑、按日期范围导出运行日志、命令行参考卡片；管理员不能提交下载任务
- 📝 运行日志按天写入 `config/log/YYYY-MM-DD.log`，管理网页按日期范围合并导出（单次 ≤15 天、跳过无日志日期）

**Android 客户端**

- 📱 原生 Kotlin + Jetpack Compose 客户端（包名 `com.catdock.app`，Android 7.0+）：登录、任务提交与列表、暂停 / 恢复 / 删除 / 置顶、m3u8 边下边看（Media3 ExoPlayer + 自绘玻璃控制层：播放 / 拖动进度 / 横屏全屏 / 1.0–2.0x 倍速 / 长按 2x 快进 / 左右半屏上下滑调亮度与音量 / 横向滑动粗定位进度）、聊天室、过滤规则、管理员运维面板（用户 / IP 封禁 / 过滤模板 / `AUTH_KEY` / 日志导出）
- 🔑 登录只需「服务器完整链接（含 URL 前缀）+ `AUTH_KEY` + 用户名/密码」，与网页两层认证一致；支持多账号保存与一键切换，各账号令牌独立
- 🛡️ 凭据加密与静默重登：`AUTH_KEY` 与密码经 Android Keystore（AES-256-GCM，密钥不可导出）加密后本地保存，磁盘无明文；令牌过期 / 切换网络后自动重新登录，凭据确认失效或网络不可达时才停留登录页
- 🎨 「晨雾极光」单主题：浅底晨雾色板 + 四层流动极光带背景 + 玻璃 bento 卡片 + 极光渐变 CTA；触控热区 ≥48dp、对比按 ≥4.5:1 校准，系统关闭动画时自动降级为静态极光。App 端不再提供亮暗切换（网页端仍是八套色板 × 亮暗）

**安全与调试**

- 🛡️ SSRF 防护（默认开启）拦截内网/回环/云元数据地址，含重定向逐跳校验（最多 5 跳）；`banip` 与网页均可管理封禁；补充 IPv6 保留网段（`::/96`、`64:ff9b::/96`）防止绕过
- 🚦 每 IP 60 秒内最多 60 次请求（超限 429），认证先于限流；预览播放列表与分片端点豁免限流；请求体上限 1MB
- 🔑 `hmac.compare_digest` 恒定时间比较防时序攻击；日志自动脱敏 URL 中的 token/sign/key 等敏感参数；`/tasks` 响应隐藏 `_cookie`、`_referer`、`_user_agent`
- 🔒 令牌角色实时同步：`verify_auth_token_full` 从 DB 实时读取用户角色，管理员被降权后旧令牌立即失效为普通用户；令牌剩余时间少于 30 分钟时自动签发新令牌（`X-New-Token` 响应头），前端自动检测并更新
- 🔒 /switch-user 接口密码错误或目标用户不存在时计入 IP 级失败计数，防止低速爆破或故意锁定管理员
- 🔒 ReDoS 正则防护：`filters.py` 启发式检查拒绝嵌套量词等危险构造，编译前预检 replacement 回引用有效性
- 🔒 curl 探测移除 -k：无扩展名链接探测不再跳过 TLS 证书校验，实际下载保留 -k 以兼容自签名证书源站
- 🐞 调试模式：容器内 `debug yes/no/show` 经 SIGUSR1/SIGUSR2 即时切换详细日志（纯运行时开关，不写配置文件，重启恢复关闭）

## 📁 项目结构

```text
catdock/
├── core/                # 🐍 核心 Python 模块（容器内平铺到 /home/downloader/）
│   ├── main.py          # 🚀 服务入口（启动编排 + banner）
│   ├── api_server.py    # 📡 HTTP API 服务（路由/认证/限流/网页托管）
│   ├── webui.py         # 🖥️ 网页控制台页面加载
│   ├── downloader.py    # 📥 下载核心（命令构建/重试/worker/文件处理）
│   ├── app_config.py    # ⚙️ 全局配置与运行时状态
│   ├── app_logger.py    # 📝 日志输出
│   ├── task_store.py    # 💾 任务持久化与下载日志
│   ├── chat.py          # 💬 顶栏状态灯聊天室（消息 id 持久化在行内/取号器存水位文件，按天分文件存档/清理水位）
│   ├── dedup.py         # 🔁 下载去重缓存
│   ├── filters.py       # 🔍 广告拦截 + 文件名过滤/去重
│   ├── security.py      # 🛡️ SSRF 防护 / 重定向校验 / URL 脱敏 / 限流
│   ├── data_db.py       # 🗄️ data.db（封禁 IP + 用户/角色/禁用 + 令牌）
│   └── theme_prefs.py   # 🎨 账号默认主题色板偏好（下载用户/管理员分文件落盘）
├── cli/                 # 🔧 命令行工具（容器内加入 PATH，可直接执行）
│   ├── banip            # 🔧 IP 封禁管理 CLI（show/add/del）
│   ├── userctl          # 👤 下载用户管理 CLI（add/del/password/ban/unban）
│   ├── adminctl         # 🛠️ 管理员账户管理 CLI（add/del/password/list）
│   └── debug            # 🐞 调试模式运行时开关（yes/no/show，经 SIGUSR1/SIGUSR2 切换）
├── web/                 # 🖥️ 前端资源（容器内平铺到 /home/downloader/）
│   ├── login.html       # 🔑 登录页（按角色自动跳转）
│   ├── user.html        # 🖥️ 下载控制台（普通用户）
│   ├── admin.html       # 🛠️ 管理控制台（管理员）
│   ├── shared.css       # 🎨 三页共享样式（经占位符注入各页面）
│   ├── shared.js        # ✨ 三页共享脚本（会话随机色板/亮暗记忆/顶栏菜单）
│   ├── VERSION          # 🏷️ 版本号唯一来源（单行纯文本，无扩展名，PEP440 日期轨如 26.12.1）
│   ├── favicon.ico      # 🌐 网页图标
│   ├── vendor/          # 📦 前端第三方库（hls.min.js，构建时内联进 user.html）
│   └── svg/             # 🎨 主题图标 SVG 素材（按用途分类，供页面内联使用，不随镜像打包）
│       ├── brand/       # 🏷️ 品牌标识（logo）
│       ├── common/      # 🧩 通用图标（avatar / empty-task）
│       ├── button/      # 🔘 操作按钮图标（play / pause / resume / delete / pin / star / download / dice / add / refresh）
│       ├── card/        # 🗂️ 卡片标题图标（用户管理 / IP 封禁 / 服务器配置 / 日志导出 / CLI / 新建任务 / 任务 / 服务信息）
│       ├── info/        # ℹ️ 服务信息行图标（版本 / 端口 / 前缀 / SSRF / 并发 / 同视频 / 过滤规则 / 用户数 / 健康）
│       └── status/      # ✅ 状态反馈图标（check / cross / hourglass / user / block / warning）
├── Android/             # 📱 Android 客户端（Jetpack Compose，不参与镜像构建）
│   ├── app/src/main/java/com/catdock/app/
│   │   ├── data/        # 🔌 Retrofit API 客户端 / 多账号会话 / Keystore 加密凭据
│   │   ├── ui/          # 🎨 登录 / 任务 / 聊天 / 运维 / 我的 / 播放器 / 主题（Compose）
│   │   ├── MainActivity.kt    # 🚪 入口 Activity（Edge-to-Edge）
│   │   ├── CatdockApp.kt      # 🧩 Application 装配
│   │   └── CrashHandler.kt    # 🐞 崩溃捕获与反馈页
│   ├── app/build.gradle.kts   # 📦 应用配置（applicationId / minSdk 24 / targetSdk 35）
│   ├── VERSION          # 🏷️ Android 版本号唯一来源（PEP440 语义轨如 1.2.5）
│   └── gradlew          # 🔧 Gradle Wrapper（构建需 JDK 17 + Android SDK 35）
├── sh/                  # 📜 Shell 脚本
│   ├── entrypoint.sh    # 🚀 容器启动脚本
│   ├── deploy.sh        # 📦 镜像构建/推送/清理脚本（本地使用；仓库不写死 token，凭证走 --token 或 GH_TOKEN/GITHUB_TOKEN）
│   └── bump_version.sh  # 🏷️ 版本号维护（PEP440：网页日期轨 / Android 语义轨，自动推导 versionCode）
├── config/              # ⚙️ 配置模板（系统级开关走 docker-compose 环境变量，无配置文件）
│   ├── admin_config.example.json # 🔑 管理员热配置模板（真实 admin_config.json 运行时挂载）
│   └── filter_rules.json    # 🔍 过滤规则配置（广告拦截 + 文件名过滤）
├── bin/                 # 📥 第三方二进制
│   └── N_m3u8DL-RE      # 📥 核心下载工具(Linux版, N_m3u8DL-RE 0.6.0-beta)
├── Dockerfile           # 🐳 Docker 构建文件（根目录，便于 docker build .）
├── docker-compose.yml   # 📋 Docker Compose 配置
└── README.md            # 📖 本文档
```

## 🚀 快速开始

### 1. 准备宿主机目录

```bash
mkdir -p /youdir/{config,user,temp,downloads}
```

把 `/youdir` 换成实际存放路径。四个目录分别对应：配置与数据库（每日日志写入其中的 `log/`）、每用户配置/日志、下载缓存分片与暂存区、最终成品视频。

### 2. 修改 docker-compose.yml

```yaml
services:
  catdock:
    container_name: catdock
    build: .
    image: ghcr.nju.edu.cn/divinely3558/catdock
    restart: always
    volumes:
      - /youdir/config:/home/downloader/config
      - /youdir/user:/home/downloader/user
      - /youdir/temp:/home/downloader/temp
      - /youdir/downloads:/home/downloader/downloads
    # host 网络模式：容器直接使用宿主网络栈，socket 拿到的即为客户端真实 IP
    # （IPv4/IPv6），避免 bridge 下 docker-proxy NAT 把所有连接记成网关 IP、
    # 隐藏真实攻击者并误封宿主网关。端口不再经 ports 映射，由 API_PORT 指定。
    # 仅 Linux 支持 host 模式。
    network_mode: host
    dns:               # 显式指定 DNS，避免宿主机 DNS 未就绪时容器解析失败
      - 223.5.5.5
      - 223.6.6.6
      - 114.114.114.114
      - 119.29.29.29
    environment:
      - URL_PREFIX=qj52lajx # 🔒 必须设置：URL 路径前缀（建议 8 位以上随机字符串）
      - API_PORT=5000 # 📡 监听端口（host 模式下直接占用宿主端口）
      - SSRF_PROTECTION=true # 🛡️ SSRF 防护：true=拦截内网地址，false=允许内网下载
      - MAX_CONCURRENT_TASKS=20 # 📊 每用户最大并发下载数（超出进入该用户排队队列）
      - MAX_TOTAL_RUNNING=50 # 🚧 全局同时下载数安全上限（所有用户 running 总和）
      - SAME_VIDEO_BY_FILENAME=true # 🎬 同视频模式：同名视频多链接轮流调度
      # 🗄️ 数据库后端：不配置默认 SQLite（config/data.db，零依赖）；取消下行注释切换
      # 为 MySQL（目标库需提前建好、账号有建表权限，切换视为全新部署不迁移数据）：
      # - DATABASE_URL=mysql://catdock:你的密码@your-mysql-host:3306/catdock
```

> `AUTH_KEY` 不在这里配置：它存于 admin_config.json 的 `auth_key`，首次启动自动随机生成，之后在管理网页热更新。系统级开关改动需重建容器生效；调试模式用容器内 `debug yes/no` 即时切换。

### 3. 构建并启动

```bash
docker-compose up -d --build
docker logs -f catdock     # 查看启动信息
```

容器启动后依次输出：① 硬件初始化等待与网络就绪检测结果；② **启动 banner**（版本号、端口/前缀/SSRF/并发/同视频/过滤规则摘要、猫抓发送地址与请求体模板、API 接口列表）；③ **首次启动凭据**（仅首启打印一次）：自动生成的 `AUTH_KEY`（14 位，含大小写字母、数字与 `!@#$%^&*` 符号）与默认管理员 `admin` 的 14 位随机初始密码，请妥善保存并尽快修改。

## 📂 目录挂载说明

四个容器目录全部挂载到宿主机，重建容器数据不丢：

| 容器路径 | 宿主机路径 | 用途 |
| --- | --- | --- |
| `/home/downloader/config` | `/youdir/config` | 系统配置、管理员热配置、全局过滤模板、data.db、每日日志 `log/`、聊天存档 `chatlog/` |
| `/home/downloader/user` | `/youdir/user` | 每用户配置目录 `user/<用户名>/`：任务、日志、个人过滤规则 |
| `/home/downloader/temp` | `/youdir/temp` | 下载缓存分片与暂存区，按用户隔离 `temp/<用户名>/`（合并 / 转封装中间文件落在 `temp/<用户名>/.staging/<任务名>/`） |
| `/home/downloader/downloads` | `/youdir/downloads` | 最终视频成品，按用户隔离 `downloads/<用户名>/`；成品由暂存区原子改名写入，成品文件名下不会出现半成品（直链续传期间同目录有 `.part` 临时文件） |

`config` 目录中生成/保存的文件（均首启自动生成）：

| 文件 | 说明 |
| --- | --- |
| `admin_config.json` | 管理员热配置：`auth_key` 认证密钥（管理网页修改即时生效） |
| `filter_rules.json` | 全局过滤规则模板，新用户首次使用时自动复制一份 |
| `data.db` | SQLite 数据库（封禁 IP + 用户/角色/禁用状态 + 认证失败计数 + 令牌吊销登记）；用 MySQL 时不使用本文件 |
| `log/` | 每日运行日志 `YYYY-MM-DD.log`，含全部日志级别 |
| `chatlog/` | 聊天室每日存档 `YYYY-MM-DD.log`（每行一条消息） |
| `chat_cleared.json` | 聊天清理水位（各账号已清理到的消息 id，含结构版本标记）与新消息取号器 `_next_id`（与文件行号解耦，存档被外部清理/重建后 id 仍单调递增） |

`user/<用户名>/` 下每个用户独立的文件：

| 文件 | 说明 |
| --- | --- |
| `tasks.json` | 该用户未完成的任务列表（完成后自动清除，无需手工编辑） |
| `success.log` / `failure.log` | 该用户已成功 / 失败的 URL 记录，用于去重；`failure.log` 在容器启动时自动清空以允许重试 |
| `filter_rules.json` | 该用户的个人过滤规则（网页「过滤规则」编辑器保存，即时生效） |

> 删除用户时其 `user/<用户名>`、`temp/<用户名>`、`downloads/<用户名>` 三个目录一并删除，数据不可恢复（管理网页删除前有明确确认提示）。

## 🔌 猫抓插件配置

猫抓（Cat Catch）通过 **数据发送** 功能直接调用容器的 HTTP API。

**配置步骤**：设置 → 数据发送 → 填写发送地址与请求体 → 保存。

1. **发送地址**（前缀以 `qj52lajx` 为例，必须带前缀）：

   ```
   http://你的容器IP:5000/qj52lajx/download
   ```

2. **请求体**（JSON，须包含两层认证与用户字段）：

   ```json
   {
     "url": "${url}",
     "saveName": "${title}_${now}",
     "referer": "${referer}",
     "cookie": "${cookie}",
     "userAgent": "${userAgent}",
     "key": "<你的AUTH_KEY>",
     "user": "<你的user>",
     "password": "<你的password>",
     "format": "mp4"
   }
   ```

**使用流程**：浏览器打开视频网页 → 猫抓捕获 m3u8 或直链 → 点资源列表中的 **发送** → 任务即提交到容器执行，成品落在宿主机 `/youdir/downloads/<用户名>/`。

**请求体占位符**由猫抓在发送时替换为实际值（服务端无需也无法解析）：

| 变量 | 含义 | 用途 |
| --- | --- | --- |
| `${url}` | 当前资源下载链接（m3u8/直链） | 填入 `url`，**必填** |
| `${title}` | 资源标题（来自页面/文件名） | 填入 `saveName` |
| `${now}` | 当前毫秒时间戳 | 建议拼在 `saveName` 后防重名 |
| `${referer}` | 来源页面地址 | 填入 `referer`，部分站点必需 |
| `${cookie}` | 浏览器 Cookie | 填入 `cookie`，部分站点必需 |
| `${userAgent}` | 浏览器 User-Agent | 填入 `userAgent`，按需 |

> - `key`、`user`、`password` **不是**猫抓变量，需在「数据发送」配置中手填真实值。三者任一不符即返回 403；`AUTH_KEY` 变更后需同步更换 `key`。
> - `saveName` 建议默认写 `${title}_${now}`：同网页常有多个同名视频，加时间戳可避免被去重/合并成一个；想合并同一视频的多条链接则只写 `${title}`。
> - 直链（mp4/mkv/ts/flv/f4v/avi/webm/mov/wmv）同样支持，自动走 curl；无扩展名的下载页链接与 JSON 调度链接也能自动识别解析，详见[直链视频下载](#直链视频下载与-f4v-支持)。
> - 建议使用猫抓 2.3.8+ 版本（支持 `${cookie}` 标签）。

## 🖥️ 网页控制台

内置三个零依赖单文件网页，浏览器直接访问：

| 页面 | 地址（前缀以 `qj52lajx` 为例） | 说明 |
| --- | --- | --- |
| 登录页 | `http://你的容器IP:5000/qj52lajx/login.html` | 统一入口，登录后按角色自动跳转 |
| 下载控制台 | `http://你的容器IP:5000/qj52lajx/user.html` | 普通用户页面 |
| 管理控制台 | `http://你的容器IP:5000/qj52lajx/admin.html` | 管理员页面（无下载功能） |

> **旧地址 302 兼容**：`/{prefix}`、`/{prefix}/`、`/index.html`、`/login`、`/login/`、`/user`、`/user/`、`/admin`、`/admin/`、`/admin/index.html` 在浏览器打开时跳转到对应 `.html` 规范地址；仅作用于 GET 网页访问，`POST /{prefix}/login` 等 API 路径不受影响。

- **登录**：填 `AUTH_KEY` + 用户名/密码换取 2 小时令牌；管理员自动进管理控制台，普通用户进下载控制台。浏览器只保存令牌与用户名（明文密钥/密码不落盘），「退出」吊销服务端令牌，令牌过期需重新登录
- **新建下载**（下载控制台）：粘贴视频 URL、填保存文件名（选填）、选输出格式（MP4/MKV，默认 MP4）；高级选项（Referer / Cookie / User-Agent）为悬浮面板，展开不撑高卡片，点面板外 / Esc / 再点触发条关闭；提交结果以悬浮 toast 提示
- **任务列表**：每 3 秒递归轮询刷新（同一时刻仅一个请求在途），只显示**当前登录用户自己的任务**；显示文件名、状态徽章（排队中·第 N 位 / 收集中 / 下载中 / 合成中 / 已暂停）、进度条与分片计数；下载结束进入转封装时（任务带 `stage: "muxing"`）徽章显示「合成中」；点任务弹出详情（任务 ID、全部链接、重试次数等），可暂停 / 继续 / 删除，排队任务可一键置顶；下载中或已暂停的 m3u8 任务详情里有预览按钮，点击即可边下边看已缓存分片（仅 TS 流，fMP4 提示暂不支持，任务结束时预览自动停止）；任务成功或失败后自动从列表移除；删除任务时弹出气泡确认框（Popconfirm），点击空白处取消
- **外观菜单**（左上角猫爪）：「🎨 主题色」在八套色板间循环（仅当前会话有效）、「亮暗切换」（手动选择后长期记忆）；版本号左侧星星可把当前色板设为账号默认；顶栏实时显示服务健康状态
- **状态灯聊天室**：点顶栏状态灯打开聊天弹窗，与所有登录用户（含管理员）共用频道；有新消息时状态灯变蓝（与服务异常红灯区分），点开即恢复绿色；消息显示发送者与时间（跨天有分隔线），自己的靠右；消息 id 持久化在行内（与文件行号解耦，外部清理/重建存档后 id 仍单调递增，清理水位不会失准）；底部可「清除聊天记录」（按账号记水位，刷新/重登/换设备后不再显示，点击前弹出气泡确认框；水位超过最大 id 时视为失效自动清零，聊天室自愈）与「导出聊天记录」（最近 7 天合并为单个 .log）
- **账号菜单**（右上角）：修改密码（旧密码 1 遍 + 新密码 2 遍，成功后全部令牌吊销并回登录页）、切换用户（填目标账号用户名+密码即可换号，无需重填 AUTH_KEY，支持跨角色）、过滤规则编辑、退出（红色）
- **服务信息卡片**（页面底部常驻）：版本号与运行配置摘要（端口/前缀/SSRF/并发/同视频/过滤开关/下载用户数），以及当前前缀对应的猫抓发送地址、请求体模板与常用 API 一览

页面均为纯静态外壳（不含任何敏感信息），所有数据操作都在 `Authorization: Bearer` 请求头中携带令牌调用 API。

## 📱 Android 客户端

源码位于 `Android/`，Kotlin + Jetpack Compose，包名 `com.catdock.app`，最低 Android 7.0（API 24），targetSdk 35。

| 模块 | 说明 |
| --- | --- |
| 登录 | 服务器完整链接（含 URL 前缀）+ `AUTH_KEY` + 用户名/密码，与网页两层认证一致；令牌 2 小时、`X-New-Token` 自动续期 |
| 任务 | 4 秒轮询任务列表；首屏是单行快捷输入格，粘贴链接可直接按默认 mp4 提交，点「更多」打开完整新建任务弹窗（文件名 / 格式 / Referer / Cookie / User-Agent，链接自动带入）；暂停 / 恢复 / 删除 / 置顶，仅显示本人任务；转封装阶段徽章显示「合成中」（与网页一致） |
| 预览 | m3u8 边下边看（Media3 ExoPlayer HLS），进入 seek 到 `resume_time`、退出上报断点续看；关闭 ExoPlayer 原生控制器，改自绘上下玻璃控制条——56dp 渐变播放钮、44dp 高可拖动进度条与时间、缓冲转圈、1.0x / 1.25x / 1.5x / 2.0x 倍速菜单、全屏开关（横屏沉浸隐藏系统栏、画面完整适应不裁剪、3 秒无操作自动隐藏控制条）；全屏手势：按住 350ms 临时 2x 快进（松手恢复所选倍速）、左半屏上下滑调亮度、右半屏上下滑调音量、横向滑动按整段约 1/4（60 秒–10 分钟）粗定位进度，操作结果以居中玻璃 HUD 提示 |
| 聊天 | 顶栏状态灯入口，新消息变蓝；5 秒轮询；自己的消息为极光渐变气泡靠右，他人不透明气泡靠左；已读水位按账号保存，支持清除与导出 |
| 运维 | 管理员 bento 仪表盘：2×2 统计格（用户 / 正常 / 已禁用 / IP 封禁）+ 五个入口格（用户管理、IP 封禁、服务器配置、过滤规则、日志导出），子功能页独立成屏并带顶部返回条 |
| 多账号 | 保存多个服务器/账号并一键切换，令牌、轮询与聊天水位各自独立 |
| 外观 | 「晨雾极光」单主题（固定浅底，不跟随系统暗色）：四层流动极光带 + 玻璃卡片 + 极光渐变 CTA，色板与配置表整体按 420ms 插值换肤（零位移零重排）；原「跟随系统 / 亮 / 暗」偏好（`AppearanceStore`）已移除 |

**凭据存储**：本地持久化用户名、角色、服务器地址与前缀；令牌、`AUTH_KEY` 与密码统一经 Android Keystore（AES-256-GCM，密钥不可导出、不随备份外流）加密后落盘，仅在令牌失效时用于静默重登。令牌失效不清账号，登录页自动回填四项；凭据被服务端明确拒绝（改密码 / 换 `AUTH_KEY` / 禁用账号）时自动清除并转人工登录，网络不可达则保留凭据待恢复。主动退出或删除账号会同步删除该账号凭据。

**构建**（需 JDK 17 与 Android SDK 35）：

```bash
cd Android
./gradlew assembleRelease
```

产物为 `app/build/outputs/apk/release/app-release-unsigned.apk`，安装前需自行签名（`*.jks`、`*.keystore`、`*.apk` 均已在 `.gitignore` 中排除，密钥不入库）。

**版本号**：取自 `Android/VERSION`（PEP440 语义轨），`versionName` 为文件原文，`versionCode` 由 `X.Y.Z` 与后缀自动推导；发布前用 `sh/bump_version.sh android patch` 递增，无需手改 `build.gradle.kts`（见「版本规则」）。

**安装提示**：自签名 APK 需在系统设置中允许「未知来源」安装；覆盖升级必须使用同一签名密钥，否则提示签名冲突——若旧版本被安装到访客空间或应用分身，需在各用户空间分别卸载后再安装（例如 `adb shell pm uninstall --user 10 com.catdock.app`）。

## 🛠️ 管理控制台

管理员登录后自动进入独立管理网页（不含下载功能，管理员账户不能提交下载任务）：

- **用户管理**：查看全部用户（用户名/角色/状态/创建时间）、添加下载用户或管理员（「添加用户」弹窗标题行勾选「添加为管理员」）、删除用户（气泡确认框，点击空白处取消，三个目录将全部删除且不可恢复）、重置密码、禁用（ban）/解禁（unban，禁用前弹出气泡确认框）；被禁用户立即无法登录且已签发令牌全部失效，密码正确也返回 403 且不计入 IP 封禁
- **IP 封禁管理**：查看封禁列表（区分手动、自动临时、自动永久）、封禁 IP（校验 IPv4/IPv6 合法性）、解封 IP（气泡确认框，同时清除失败计数与阶梯封禁统计）；若管理员自身 IP 被误封导致网页打不开，需在容器内执行 `banip del <IP>`
- **AUTH_KEY 热更新**：「服务器配置」点「随机」按钮生成新 KEY（**输入框只读、不支持手填**；固定 14 位，至少 1 大写 + 1 小写 + 1 数字 + 1-3 个符号，取自浏览器密码学随机源），保存即写回 admin_config.json 并生效（保存前弹出气泡确认框），**含管理员在内全员令牌吊销**（强制重新登录）；用户密码不变，把新 KEY 通知各用户即可，猫抓请求体中的 `key` 需同步更换
- **过滤模板**：编辑全局过滤规则模板 `config/filter_rules.json`，保存即时生效；新用户首次使用自动复制为个人规则，已有用户不受影响
- **日志导出**：选择起止日期把范围内每日日志合并导出为单个文件（单次 ≤15 天、不可选未来日期、无日志日期自动跳过），日期通过随主题配色的自绘日历面板选择（未来日期禁选，点面板外 / Esc / 滚动自动关闭）；宽屏下「服务器配置」与「日志导出」并排、结构统一（标题 → 提示条 → 控件行 → 按钮），手机端上下排列
- **顶栏与账号菜单**：与下载控制台同一套外观菜单、状态灯聊天室、修改密码、切换用户（可跨角色切到下载用户）、命令行参考卡片（`adminctl`/`userctl`/`banip`/`debug` 全量速查，桌面 3 列 / 平板 2×2 / 手机单列）
- **管理员账户改密/删除**：网页仅支持添加管理员，改密与删除只能通过容器内 `adminctl` CLI 完成（见「容器内命令行工具」），且至少保留一个管理员

## 📡 API 接口

> 所有接口路径**均需带 URL 前缀**（如 `/qj52lajx`），未带前缀返回 404。三个网页规范地址（`/login.html`、`/user.html`、`/admin.html`，旧地址 302 跳转）与 `favicon.ico`、`/health` 为公开资源，其余 API 均需认证。
>
> 推荐先 `POST /{prefix}/login` 用请求体 `key`/`user`/`password` 换取 2 小时短期令牌，后续请求带 `Authorization: Bearer <token>` 即可。**凭证不通过 URL 查询参数传递**（URL 会进浏览器历史与各级访问日志，存在泄露风险）；POST 接口兼容请求体传 `key`/`user`/`password`，供猫抓插件等第三方调用方使用。

| 接口 | 方法 | 说明 | 认证 |
| --- | --- | --- | --- |
| `/{prefix}/login.html` | GET | 登录页（纯静态外壳）；`/`、`/index.html`、`/login`、`/login/` 302 到此 | 公开 |
| `/{prefix}/user.html` | GET | 下载控制台；`/user`、`/user/` 302 到此 | 公开 |
| `/{prefix}/admin.html` | GET | 管理控制台（无下载功能）；`/admin`、`/admin/`、`/admin/index.html` 302 到此 | 公开 |
| `/{prefix}/health` | GET | 健康检查 | 否 |
| `/{prefix}/login` | POST | 登录并签发访问令牌（2 小时） | 两层凭证 |
| `/{prefix}/logout` | POST | 退出并吊销当前令牌 | 令牌 |
| `/{prefix}/switch-user` | POST | 切换到目标账号（校验目标用户名+密码，吊销当前令牌并签发新令牌，支持跨角色） | 令牌 |
| `/{prefix}/password` | POST | 修改自己的密码（旧 + 新，成功后该用户令牌全部吊销） | 令牌 |
| `/{prefix}/config` | GET | 运行配置摘要（版本/端口/前缀/开关/下载用户数，AUTH_KEY 脱敏） | 令牌 |
| `/{prefix}/download` | POST | 添加下载任务（仅下载用户，管理员不可下载） | 令牌/两层凭证 |
| `/{prefix}/tasks` | GET | 当前用户的任务列表（按登录用户过滤） | 令牌 |
| `/{prefix}/tasks/{id}` | GET | 任务详情（非本人任务返回 404） | 令牌 |
| `/{prefix}/tasks/{id}/preview.m3u8` | GET | m3u8 边下边看播放列表（实时扫描已落盘分片生成 EVENT 型列表，仅支持 TS 分片；豁免 IP 限流） | 令牌 |
| `/{prefix}/tasks/{id}/seg/<分片>` | GET | 读取已完成的分片（文件名白名单限定任务缓存目录，越权/路径穿越一律 404；豁免 IP 限流） | 令牌 |
| `/{prefix}/task/pause` | POST | 暂停任务（进度保留） | 令牌/两层凭证 |
| `/{prefix}/task/resume` | POST | 继续暂停的任务 | 令牌/两层凭证 |
| `/{prefix}/task/delete` | POST | 删除任务（同时删除已下载文件） | 令牌/两层凭证 |
| `/{prefix}/task/pin` | POST | 置顶排队中的任务（插到该用户队首，优先获得并发名额） | 令牌/两层凭证 |
| `/{prefix}/task/resume_time` | POST | 保存预览播放断点（`resumeTime` 秒） | 令牌 |
| `/{prefix}/filters` | GET / POST | 获取 / 保存自己的过滤规则（三段结构，即时生效） | 令牌 |
| `/{prefix}/theme` | GET / POST | 获取 / 设置本账号默认色板（`palette` 取 `default`/`pixel`/`tech`/`morandi`/`random`，未设置返回 `random`） | 令牌 |
| `/{prefix}/chat` | GET / POST | 拉取聊天消息（`?after=N` 增量，自动过滤本账号已清理的消息；水位超过最大 id 时视为失效自愈）/ 发送消息（`message`/`msg`，id 持久化在行内与文件行号解耦，写入按天分文件的存档，不可撤回） | 令牌 |
| `/{prefix}/chat/clear` | POST | 清除聊天记录（记录本账号清理水位，存档不删除） | 令牌 |
| `/{prefix}/chat/export` | GET | 导出聊天存档（固定最近 7 天含今天，合并为单个 .log） | 令牌 |
| `/{prefix}/admin/users` | GET | 全部用户列表（角色/状态/创建时间） | 管理员 |
| `/{prefix}/admin/users/add` | POST | 添加下载用户或管理员（`role` 传 `admin` 即建管理员） | 管理员 |
| `/{prefix}/admin/users/delete` | POST | 删除下载用户（连同配置/缓存/成品三个目录） | 管理员 |
| `/{prefix}/admin/users/password` | POST | 重置下载用户密码 | 管理员 |
| `/{prefix}/admin/users/ban` / `unban` | POST | 禁用用户（令牌立即失效）/ 解禁 | 管理员 |
| `/{prefix}/admin/bans` | GET | 封禁 IP 列表（IP/封禁时间/原因） | 管理员 |
| `/{prefix}/admin/bans/add` | POST | 手动封禁 IP（校验 IPv4/IPv6，永久封禁） | 管理员 |
| `/{prefix}/admin/bans/delete` | POST | 解封 IP（同时清除失败计数与阶梯封禁统计） | 管理员 |
| `/{prefix}/admin/logs/export` | GET | 导出日志（`?start=&end=`，单次 ≤15 天、不可选未来、无日志日期自动跳过） | 管理员 |
| `/{prefix}/admin/auth-key` | POST | 热更新 AUTH_KEY（全员令牌吊销；`newKey` ≥8 位，网页仅支持「随机」生成 14 位） | 管理员 |
| `/{prefix}/admin/filters` | GET / POST | 获取 / 保存全局过滤模板（新用户首次使用复制） | 管理员 |
| `/{prefix}/reload` | POST | 重载 admin_config.json 与全局过滤模板（`auth_key` 变更则全员令牌失效） | 管理员 |

### POST /{prefix}/download

请求体（全部字段如下，未标必填的可省略）：

```json
{
  "url": "https://example.com/stream.m3u8",
  "saveName": "我的视频",
  "referer": "https://example.com/",
  "cookie": "session=abc123",
  "userAgent": "Mozilla/5.0...",
  "key": "<你的AUTH_KEY>",
  "user": "<你的user>",
  "password": "<你的password>",
  "format": "mp4"
}
```

| 参数 | 必填 | 默认值 | 说明 |
| --- | --- | --- | --- |
| `url` | 是 | — | m3u8 或直接视频链接（mp4/mkv/ts/flv/f4v/avi/webm/mov/wmv 等直链自动走 curl；`.f4v` 下载后自动改名 `.mp4`；无扩展名链接自动嗅探类型；JSON 调度响应自动解析真实地址） |
| `saveName` | 否 | `download_<任务ID>` | 保存文件名（不含扩展名，扩展名由输出格式决定） |
| `format` | 否 | `mp4` | 逐任务输出格式 `mp4` / `mkv` |
| `referer` / `cookie` / `userAgent` | 否 | 空 | 来源页 / 认证 Cookie / 自定义 UA，部分站点必需。三者最终都以请求头下发：m3u8 侧统一 `-H "Referer: …"` / `-H "Cookie: …"` / `-H "User-Agent: …"`，直链 curl 侧用 `-H` 与 `-A` |
| `key` | 是\* | — | 第一层认证，须与 admin_config.json 的 `auth_key` 一致（字段名也接受 `auth_key`） |
| `user` | 是\* | — | 用户名：`userctl add` 创建的下载用户（管理员不能提交下载），成品存入该用户隔离目录 |
| `password` | 是\* | — | 第二层认证：该用户创建/改密时设置的密码 |

> 标 `是*` 的三个字段在用 `Authorization: Bearer <token>` 调用时可全部省略；猫抓等第三方仍走请求体传递。

**saveName 建议**：同网页常有多个同名视频，默认写 `"${title}_${now}"`（`${now}` 为猫抓替换的毫秒时间戳）可避免被文件名去重/同视频合并当作同一个而只下载一个；若正是想合并同一视频的多条链接（多 CDN / 多清晰度），则只传 `"${title}"`。完全省略时服务端用 `download_<任务ID>` 命名。文件名会依次经过 `filename_filter` → `filename_dedup` → 段级去重，最终扩展名由输出格式决定。

> 服务端在提交入口对任务名做兜底净化：去除首尾空白与半角点（站点标题常自带全角句号、扩展名被过滤词删除后也可能残留尾点，若不清净则成品文件无法匹配，任务被误判失败而整片反复重下并堆积 `.copy` 文件）；净化或过滤后为空时回落为 `download_<任务ID>`，任务结束时自动清扫 `.copy` 残留。净化后还会按 UTF-8 字节截断到 245 字节（为 `.part` 等后缀预留 10 字节，主流文件系统单目录项上限 255 字节），超长标题因此不会让暂存区半成品名超出上限而失败。

响应：成功为 `{"success": true, "taskId": "abc12345", "message": "下载任务已添加", "duplicate": false, "output_format": "mp4"}`。其余情形：

- **同 URL 重复提交**（同一用户）：`success: true` + `duplicate: true` + `message: "检测到重复链接，已复用任务"`，返回既有 `taskId`
- **成品文件已存在**：`success: false` + `duplicate: true` + `message: "文件已存在，跳过下载"`
- **命中广告关键字**：`success: false` + `blocked: true` + `keyword` + `message: "检测到广告内容，已拦截。关键字: 广告"`

### POST /{prefix}/login

请求体提交 `key`（或 `auth_key`）/`user`/`password`，两层认证通过后签发 2 小时令牌：

```json
{ "key": "<你的AUTH_KEY>", "user": "<用户名>", "password": "<用户密码>" }
```

```json
{ "success": true, "data": { "token": "<访问令牌>", "role": "admin 或 user", "expiresIn": 7200 } }
```

> **失败计数与封禁**（详见「容器内命令行工具」的自动封禁机制）：`AUTH_KEY` 错误 / 用户不存在计入 **IP 级**计数（10 分钟 10 次 → 临时封 30 分钟 → 再犯永久）；用户存在但密码错误计入**账号级**计数（10 分钟 5 次 → 锁定该账号 30 分钟，锁定期内再错以本次尝试为起点重新计算，到期自动解锁）。认证成功清零该 IP 与该账号计数；**被禁用用户**无论持账号密码还是旧令牌均返回 403「账号已被禁用」，且**不计入**封禁计数（不会因客户端频繁轮询误封来源 IP）。

### POST /{prefix}/logout

请求头携带 `Authorization: Bearer <token>`，服务端将该令牌在 `data.db` 的 `auth_tokens` 表置 `revoked`，全端即刻失效：

```bash
curl -X POST -H "Authorization: Bearer <token>" http://容器IP:5000/{prefix}/logout
```

> 令牌签名依赖 AUTH_KEY 且签发时登记唯一 `jti`，每次业务请求同时校验签名与吊销状态。除网页「退出」外，`userctl password` 改密、禁用用户、删除用户会使该用户全部令牌失效；热更新 AUTH_KEY 或 `/reload` 导致 KEY 变化会使**全员**令牌失效（签名同时作废）。过期登记行在下次签发时自动清理。

### POST /{prefix}/switch-user

网页菜单「切换用户」调用：已持有效 Bearer 令牌时**无需 AUTH_KEY**，提交目标账号用户名+密码，校验通过后吊销当前令牌、签发目标账号新令牌并按角色自动跳转（支持普通用户 ↔ 管理员跨角色）。

```json
{ "username": "<目标用户名>", "password": "<目标用户密码>" }
```

响应同 `/login`。目标账号不存在或已禁用返回 403；密码错误返回 403 并计入**目标账号**的账号级失败计数（与登录接口同一套计数）。

### 任务控制接口（pause / resume / delete / pin）

四个接口请求体格式一致（`taskId` + 凭证），且均校验任务所有权——非本人任务一律按「任务不存在」返回，不泄露他人任务信息：

```json
{ "taskId": "<任务ID>", "key": "<你的AUTH_KEY>", "user": "<你的user>", "password": "<你的password>" }
```

- **pause**：优雅终止下载进程（N_m3u8DL-RE 保存进度、curl 保留断点文件），任务转「已暂停」
- **resume**：继续暂停的任务，重走文件命中检查后启动下载（断点续传）
- **delete**：删除任务并**同时删除已下载文件与临时文件**（不可恢复）；容器重启后暂停任务会自动继续
- **pin**：把排队中（`queued`）的任务插到**该用户自己队列**的队首，优先获得下一个并发名额；非排队任务调用无效果

### GET /{prefix}/tasks 与 GET /{prefix}/tasks/{id}

```bash
curl -H "Authorization: Bearer <token>" http://容器IP:5000/{prefix}/tasks
curl -H "Authorization: Bearer <token>" http://容器IP:5000/{prefix}/tasks/{id}
```

```json
{ "success": true, "data": [ { "id": "abc12345", "urls": ["https://example.com/stream.m3u8"], "save_name": "我的视频", "status": "running", "progress": 45 } ] }
```

> 列表按登录用户过滤；详情接口传不存在的 id 或非本人任务返回 `{"success": false, "message": "任务不存在"}`。响应已隐藏 `_cookie`、`_referer`、`_user_agent`；同视频模式下 `urls` 可能含多个链接。

### 预览断点接口（resume_time）

边下边看播放器在**关闭预览窗口或切换其他任务预览**时自动上报当前播放位置（`{ "taskId": "…", "resumeTime": 秒 }`，仅 Bearer 令牌），写入任务记录 `preview_resume_time`，同一任务下次打开即从断点续播；任务结束（完成/失败/删除）时上报 `resumeTime: 0` 清除。非法任务或非本人任务返回 404。

### POST /{prefix}/reload

重载 admin_config.json（`auth_key`）与全局过滤模板 config/filter_rules.json，并重连 data.db；**仅管理员可用**（管理网页无入口）：

```bash
curl -X POST -H "Authorization: Bearer <管理员令牌>" http://容器IP:5000/{prefix}/reload
```

若重载后 `auth_key` 变化（文件被外部修改），全员令牌自动吊销，需用新 KEY 重新登录。系统级开关（docker-compose 环境变量）不随 `/reload` 重载，需重建容器生效。日常使用中管理网页的保存本身即时生效，通常无需调用本接口。

### GET /{prefix}/health

无需认证但**必须带 URL 前缀**，返回 `{"success": true, "status": "ok"}`。

> 示例：`URL_PREFIX` 设为 `qj52lajx` 时，完整路径为 `/qj52lajx/download`。

## ⚙️ 配置说明

### docker-compose.yml 配置

完整示例见[快速开始](#-快速开始) 第 2 步。四个挂载卷缺一不可：`config`（配置、data.db 与每日日志 log/）、`user`（每用户任务/日志/个人过滤规则）、`temp`（下载缓存分片与暂存区）、`downloads`（成品视频）；重建容器（`up -d --build` / 换新镜像）后数据全部保留。

### 环境变量

| 变量名 | 说明 | 默认值 | 必填 |
| --- | --- | --- | --- |
| `URL_PREFIX` | URL 路径前缀（所有接口必须；未设置时程序拒绝启动） | 空 | **是** |
| `API_PORT` | 服务监听端口（host 模式下直接占用宿主端口） | 8080 | 否 |
| `SSRF_PROTECTION` | SSRF 防护开关，`false` 允许内网地址下载 | true | 否 |
| `MAX_CONCURRENT_TASKS` | **每用户**同时下载任务数上限，超出进入该用户自己的 FIFO 队列（不限长度） | 20 | 否 |
| `MAX_TOTAL_RUNNING` | 全局同时下载任务数安全上限（所有用户 `running` 总和），防止过载 | 50 | 否 |
| `SAME_VIDEO_BY_FILENAME` | 同视频模式：`true` 同名视频多链接聚合轮流调度 | false（compose 示例默认开启） | 否 |
| `DATABASE_URL` | 数据库后端：不设置用 SQLite；`mysql://用户:密码@主机:3306/库名` 切换 MySQL（切换视为全新部署，不自动迁移数据） | 空（SQLite） | 否 |

> 布尔型取值：`true/1/yes/on` 为开，`false/0/no/off` 为关；未设置或无法识别时用默认值。系统级开关改动需 `docker-compose up -d` 重建容器生效；`AUTH_KEY` 存于 admin_config.json 的 `auth_key`（首启自动生成，管理网页热更新无需重启）；调试模式不属于配置，用容器内 `debug yes/no` 即时切换。

### 数据库后端

默认 **SQLite**（`config/data.db`，零外部依赖）。需集中管理或与其他服务共享时切换 **MySQL**：

1. 提前建库建账号（账号需有建表权限，容器首启自动建表）：

   ```sql
   CREATE DATABASE catdock CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
   CREATE USER 'catdock'@'%' IDENTIFIED BY '你的密码';
   GRANT ALL PRIVILEGES ON catdock.* TO 'catdock'@'%';
   FLUSH PRIVILEGES;
   ```

2. 在 `environment` 加 `- DATABASE_URL=mysql://catdock:你的密码@your-mysql-host:3306/catdock`
3. `docker compose up -d --build` 重建容器

> **切换视为全新部署**：SQLite ↔ MySQL 不自动迁移数据，MySQL 首启走「创建默认管理员 `admin` + 14 位随机密码（见启动日志）」流程，旧库中的用户/封禁/令牌不会带过去；需要迁移请手工导出导入。
>
> **MySQL 8**：默认认证插件 `caching_sha2_password` 已由镜像内置的 `python3-cryptography` 支持（改回 `mysql_native_password` 亦可连通）；服务端 `wait_timeout` 回收空闲连接时，驱动在每次访问前自动 `ping` 重连。
>
> **连接失败诊断**：不抛 pymysql 原始堆栈，而是按错误码翻译成中文提示——`2003`（Connection refused）列出 6 条可操作排查项（MySQL 监听、IP/端口、容器网络、防火墙、`bind-address`、服务启动），`1045` 提示检查账号密码，超时提示网络不可达；SQLite 侧报错显示文件路径，MySQL 侧显示连接目标。

### 启动网络检测

容器启动时依次 `ping` 阿里 DNS（`223.5.5.5`）、114 DNS、百度域名与 `http://www.baidu.com`，**任一通过**即视为可达、**连续 2 次**通过才算网络稳定；最长等待 10 分钟（每 5 秒一次），稳定后预热一次 DNS，启动服务前再等 3 秒。即使超时也会照常启动，下载过程中自动重试。

### 健康检查接口

`GET /{prefix}/health`（需带前缀、无需认证）返回 `{"success": true, "status": "ok"}`，可用于外部监控、负载均衡探针或自行配置 `healthcheck`：

```yaml
healthcheck:
  test: ["CMD", "curl", "-f", "http://localhost:5000/qj52lajx/health"]
  interval: 30s
  timeout: 10s
  retries: 3
  start_period: 60s # 启动阶段含网络就绪检测，建议宽限 ≥ 1 分钟
```

## 📋 任务持久化

### 工作原理与恢复机制

任务列表按用户自动保存到各自的 `user/<用户名>/tasks.json`（状态变更即写，2 秒节流、关键节点强制落盘并 `fsync()` 刷盘；临时文件名加 pid + 随机后缀避免并发冲突；每用户独立 try-except，单用户失败不影响其他用户），任务完成或失败后立即从内存与该文件同步清除，因此**文件中只包含尚未结束的任务**。任务创建时存储 `_output_format`、`_referer`、`_cookie`、`_user_agent` 等字段，容器重启后恢复使用原格式与请求头。容器重启/重建时（任务 ID 保持不变）按以下顺序恢复：

1. 扫描 `user/` 加载全部用户的 `tasks.json`，取 `running` / `paused` / `collecting` / `queued` 任务——暂停任务重启后自动继续，排队任务保留队列位置，统一按排队序号 FIFO 重新入队后按并发名额拉起
2. 查该用户 `success.log` / `failure.log`：URL 已成功或失败过则直接清除残留任务记录，不重复写日志
3. 检查 downloads 目录是否已有完整成品（≥100KB 的 mp4/mkv，m3u8 同样检查文件大小，过小文件删除后重新下载避免残缺文件被误判为完成）→ 直接收尾
4. 检查暂存区是否有未转换的源文件（`.ts` / `.mux.mp4` / 直链下载后未改名的 `.f4v`）→ 自动补合成/补改名；旧版本遗留在 `downloads/<用户名>/.staging` 的中间文件会在启动时迁移到缓存目录暂存区，迁移后仍可续合成
5. 只清理缓存目录中陈旧的 `.tmp` 锁文件，m3u8 分片（`.ts`/`.m4s`）与直链断点文件**保留**供工具续传：直链走 `curl -C -`，m3u8 重新拉起 N_m3u8DL-RE；暂存区未完成的成品只删除无续传价值的 `.part`，合并后的 `.ts` / `.mux.mp4` 保留供下次直接重新合成；无法续传时自动整片重下，不会误删成品
6. 视频组失败重置：5 轮失败后标记 done 的视频组，收到新 URL 时重置状态允许重试，清除 round_count 并重置 current_index

另有两处辅助行为：容器启动时自动清空各用户 `failure.log`（允许重新下载此前失败的 URL）；完成/失败的任务记录进该用户的 `success.log` / `failure.log` 用于去重。

### 暂存区与原子发布

| 阶段 | 中间文件位置 | 说明 |
| --- | --- | --- |
| m3u8 合并 | `temp/<用户名>/.staging/<任务名>/*.ts` | N_m3u8DL-RE 的 `--save-dir` 指向暂存区，下载目录不出现合并中间文件 |
| 转封装 | `temp/<用户名>/.staging/<任务名>/<成品名>.part` | ffmpeg 先写 `.part`，体积达标后 `os.replace` 到 `downloads/<用户名>/` |
| 直链下载 | `<成品路径>.part`（成品同目录） | curl 断点续传写 `.part`，完成后原子改名；旧版半成品会自动迁移为 `.part` 继续续传 |
| 合成阶段标记 | 任务字段 `stage: "muxing"` | 下载完成、转封装进行中时置位，网页与 Android 显示「合成中」；完成 / 暂停 / 恢复 / 删除时清除 |

- 暂存区根目录优先用缓存目录 `temp/<用户名>/.staging`；仅当缓存目录与下载目录位于不同文件系统时才回落到 `downloads/<用户名>/.staging`，保证改名原子性
- 暂存区如果落在下载目录内，会自动写入 `.ignore` / `.plexignore` / `.nomedia`，避免 Emby / Jellyfin / Plex 与 Android 媒体库把它当作媒体目录扫描
- 升级时自动把旧版 `downloads/<用户名>/.staging` 迁移到缓存目录并删除空目录；目标已存在则保留原位，不覆盖不删除
- 任务完成时整目录删除暂存目录；未完成时只删除 `.part`，保留 `.ts` / `.mux.mp4` 供下次直接重新合成；删除任务时暂存目录（含旧版残留）一并删除

### tasks.json 与任务状态

```
/youdir/user/<用户名>/tasks.json
```

```json
[
  {
    "id": "abc12345",
    "urls": ["https://example.com/stream.m3u8"],
    "save_name": "我的视频",
    "status": "running",
    "progress": 45,
    "user": "alice"
  }
]
```

同视频模式下 `urls` 可能含多个链接；同目录下还有该用户的 `success.log`、`failure.log`、`filter_rules.json`。

| 状态 | 说明 |
| --- | --- |
| `queued` | 排队等待并发名额（按用户各自 FIFO，位次见 `/tasks` 的 `queue_pos`） |
| `collecting` | 正在收集视频信息（任务初始阶段） |
| `running` | 正在下载中 |
| `paused` | 已暂停（断点保留，重启或点继续后续传） |

> 下载完成、进入转封装阶段时任务仍为 `running`，但会临时带上 `stage: "muxing"`；`/tasks` 接口原样返回该字段，网页与 Android 据此把徽章显示为「合成中」。合成结束、任务暂停 / 恢复 / 删除时清除。

### 重复下载防护

按用户隔离，依次检查：该用户的 `success.log` / `failure.log`（首次使用时全量读入内存缓存，之后随下载增量更新；user 键统一规范化为 'default' 避免 None/空串导致去重永不命中）→ 当前在途任务 → downloads 目录中的完整视频 → `.copy` 残留文件。前缀匹配仅精确匹配或 .copy 变体匹配，避免 "episode1" 误匹配 "episode1_extra"；`has_any_existing_file` 使用模块级字典缓存已编译的正则表达式，相同 base_name 的后续调用直接使用缓存。

### 失败重试

- 同一条链接最多尝试 **5 次**，两次之间退避 `min(5 × 2^n, 60)` 秒（5s → 10s → 20s → 40s，封顶 60 秒）；退避前会快速探测网络连通性，网络恢复后**仍等满退避时间**，避免服务端繁忙时加压重试
- 已重试次数以 `_retry_count` 写入 `tasks.json`，容器重启后继续累计而不是从零开始
- 重试耗尽后**保留**不完整文件（不删除），供后续 `curl -C -` 断点续传，与 m3u8 行为一致；直链半成品以 `.part` 形式保留，不会出现在成品文件名下；任务按失败记入该用户 `failure.log`（该文件在容器启动时清空，故重启后允许重试）
- 同视频模式下每条链接单轮只试 1 次（不叠加内部重试），失败即切换到组内下一条

### 同视频模式（SAME_VIDEO_BY_FILENAME）

设 `SAME_VIDEO_BY_FILENAME=true`（compose 示例默认开启）并重启容器后，按文件名判定同一视频：

- **聚合链接**：同一文件名的多条不同链接自动聚合为一个视频组
- **轮流切换**：每个链接尝试 1 次后切换下一个，全部失败算一个「失败回合」，累计 5 个失败回合后放弃（2 个链接时第 1 轮 链接1→链接2、第 2 轮 链接2→链接1，如此交替）
- **去重跳过**：文件名已在 `success.log` / `failure.log` 中记录时直接跳过，提示「文件 xxx 下载成功/失败」

### 直链视频下载与 f4v 支持

直链视频用 curl 下载（`-L -C -` 跟随跳转、断点续传），支持的扩展名：

```
.mp4  .mkv  .ts  .flv  .f4v  .avi  .webm  .mov  .wmv
```

- **普通直链**（mp4/mkv/ts/flv 等）：curl 先写 `<成品名>.part`，体积达标后原子改名，扩展名不变；旧版本留在成品名的半成品会自动迁移为 `.part` 继续续传
- **`.f4v` 直链**：`.f4v` 是 Adobe 碎片化 MP4 容器（文件头 `ftypf4v`），本身就是 MP4，多数播放器不认识该扩展名，故 curl 下载完成后**直接改名 `.mp4`**（不转码、不调 ffmpeg，秒级完成），中间 `.f4v` 自动删除；容器重启后发现残留未改名的 `.f4v` 也会自动补改名。极少数站点的 `.f4v` 链接实为 FLV 封装（文件头 `FLV`）：自动改用 `ffmpeg -c copy` 无损转封装为 `.mp4`，转封装失败则兜底改名 `.flv` 保留，不丢已下载数据
- **无扩展名链接自动嗅探**：部分下载链接路径本身没有扩展名（如下载页跳转 `?dl_id=295`，真实文件名在 `Content-Disposition: attachment; filename="xxx.f4v"` 响应头中）。新建任务时先发一次轻量探测（只取前 64KB），按**内容魔数（`ftyp`/`FLV`/`#EXTM3U` 等）→ Content-Disposition 文件名 → Content-Type** 判定真实类型：直链走 curl、播放列表走 N_m3u8DL-RE、无法判定按 m3u8 流程处理；HTML 网页等非媒体内容不会被误判
- **CDN 调度链接自动解析**：个别站点的媒体链接返回一小段 JSON 调度响应（如 `{"l": "https://真实CDN节点/xxx.f4v?...", "e": "0"}`）而非视频本身。下载后若文件过小（<64KB）且内容为 JSON，自动解析 `l`（兼容 `url`）字段中的真实地址、删除小文件后重新下载：真实地址须通过 SSRF 校验，最多跟 3 跳且**不消耗**重试次数；任务记录与下载日志始终保存用户提交的原始链接用于去重

## 🔍 过滤规则

三套相互独立、各有 `enabled` 开关的机制：

| 机制 | 作用 |
| --- | --- |
| `keywords`（拦截关键字） | 文件名或 URL 命中关键字时**整个下载请求被拦截**（屏蔽广告） |
| `filename_filter`（文件名过滤） | 下载时从文件名中**删除**指定关键字（不拦截下载） |
| `filename_dedup`（文件名去重） | 用正则 + 段级去重清理文件名中重复的段（不拦截下载） |

### 规则存放与编辑方式

- **每用户规则**：`user/<用户名>/filter_rules.json`。用户在下载控制台菜单「**过滤规则**」自助编辑（关键字 chips 增删、三套开关、正则保存前前端校验），**保存即时生效**，无需重启或 reload
- **全局模板**：`config/filter_rules.json`（镜像内置默认，首启复制到挂载卷）。管理员在管理控制台「**过滤模板**」编辑；**新用户**首次使用时自动复制一份作为个人规则，已有用户的规则不受影响
- 默认关键字列表为空，即不做任何拦截/过滤。以下 JSON 结构、正则语法与示例对全局模板和个人规则同样适用（文件结构完全一致）

### filter_rules.json 结构

```json
{
  "keywords":        { "enabled": true, "list": [] },
  "filename_filter": { "enabled": true, "list": [] },
  "filename_dedup":  {
    "enabled": true,
    "rules": [{ "pattern": "(\\w+)(_\\1)+", "replacement": "\\1" }]
  }
}
```

| 字段 | 说明 |
| --- | --- |
| `keywords` / `filename_filter` | 各含 `enabled`（默认 `true`）与 `list`（关键字列表，支持中英文，默认 `[]`） |
| `filename_dedup.enabled` | 默认 `true` |
| `filename_dedup.rules` | 正则规则数组，按顺序依次应用（默认 `[]`） |
| `rules[].pattern` | Python 标准正则字符串，JSON 中 `\` 须写成 `\\` |
| `rules[].replacement` | 替换文本，`\1` `\2` 引用捕获组，空字符串即删除匹配 |

**处理顺序**：`filename_filter` 关键字删除 → `filename_dedup.rules` 按数组顺序（每条循环替换到不再变化）→ **段级去重**（`filename_dedup.enabled` 为 `true` 时始终执行：按 `_` 分割文件名并去除所有重复段，含正则漏掉的非连续重复，无需额外配置）。

效果示例：

- `filename_filter.list: ["fh"]`：`abc_fhc_lka.mp4` → `abc_c_lka.mp4`
- 默认正则 `(\w+)(_\1)+` → `\1`：`abc_abc_lcksmdnc_bnh_bnh.mp4` → `abc_lcksmdnc_bnh.mp4`
- 段级去重补齐非连续重复：`abc_lcksmdnc_abc_bnh.mp4`（仅正则不去重）→ `abc_lcksmdnc_bnh.mp4`

### 正则速查

> 口诀：**正则里每个 `\`，JSON 里写两个 `\\`**（`\w`→`\\w`、`\d`→`\\d`、`\.`→`\\.`、`\s`→`\\s`、反向引用 `\1`→`\\1`）。要匹配 `.` `(` `)` `[` `]` `{` `}` `-` `\` 这些字符本身需前置 `\`（`-` 在 `[]` 内放首/末位即可），JSON 中即写作 `\\.`、`\\[`、`\\\\` 等；下划线 `_` 无需转义。

| 语法 | 含义 | 示例 |
| --- | --- | --- |
| `\w` `\d` `\s` `.` | 字母数字下划线 / 数字 / 空白 / 任意非换行字符 | `\d{4}` 匹配 `2024` |
| `[abc]` `[^...]` `[a-z]` | 字符集 / 取反集 / 范围 | `[^0-9]` 匹配非数字 |
| `+` `*` `?` | 前一项 1+ / 0+ / 0或1 次 | `colou?r` 匹配 `color`、`colour` |
| `{n}` `{n,m}` `{n,}` | 恰好 n / n 到 m / 至少 n 次 | `\d{2,}` 匹配 `20`、`12345` |
| `()` | 捕获组 | `(cat\|dog)` 匹配 `cat` 或 `dog` |
| `\1` `\2` `\g<1>` | 反向引用第 n 个捕获组（`\g<1>` 等价 `\1`，更清晰） | `(\w+)(_\1)+` 匹配 `abc_abc` |
| `^` `$` | 字符串开头 / 结尾 | `\.mp4$` 匹配以 `.mp4` 结尾 |

可直接套用的规则：

| 目的 | `pattern`（JSON 写法） | `replacement` | 效果 |
| --- | --- | --- | --- |
| 去除连续重复段 | `"(\\w+)(_\\1)+"` | `"\\1"` | `abc_abc_bnh_bnh` → `abc_bnh` |
| 删除分辨率标记 | `"_(1080p\|720p\|4K\|480p)"` | `""` | `video_1080p_e1` → `video_e1` |
| 删除 8 位日期前缀 | `"^\\d{8}_"` | `""` | `20240115_video` → `video` |
| 删除方括号标记 | `"\\[[^\\]]+\\]"` | `""` | `[原创]video` → `video` |
| 合并连续下划线 | `"_+"` | `"_"` | `abc___def` → `abc_def` |
| 下划线改空格 | `"_"` | `" "` | `My_Video_01` → `My Video 01` |
| 保留首段丢弃后缀 | `"(\\w+)_\\d+"` | `"\\1"` | `abc_123` → `abc` |

多条规则按数组顺序叠加，如「去重复段 → 删分辨率 → 删方括号 → 合并下划线」四则组合可把 `abc_abc_[AD]_1080p_bnh_bnh.mp4` 清成 `abc_bnh.mp4`。

> **编写建议**：先用 Python `re.sub(pattern, replacement, filename)` 验证；一条规则只做一件事、靠多条组合；会产生副作用的（如合并下划线）放最后。文件名被过滤后直接使用结果、日志不展示过滤过程；有广告过滤时「开始下载任务」日志追加 `过滤广告 x 个`。

### 拦截行为

命中 `keywords` 时返回 HTTP 200 + `success: false`，附 `blocked: true` 与触发的关键字，容器日志记录拦截信息。启用 `filename_filter` / `filename_dedup` 时，下载成功后自动清理文件名（效果见上方示例）。

### 输出格式

输出格式是**逐任务**参数，不是全局配置：

| 格式 | 说明 |
| --- | --- |
| `mp4` | 兼容性好，适合大多数播放器（默认） |
| `mkv` | 支持更多音轨和字幕 |

- 网页新建下载时用格式下拉框选择；猫抓请求体可固定加 `"format": "mp4"`（或 `"mkv"`）
- 不传 `format` 即 `mp4`；仅对当前任务生效，不影响其他任务

### 手动初始化 config 卷（可选）

系统级开关全部走 docker-compose.yml 环境变量（完整列表见「[环境变量](#环境变量)」小节），**没有任何 config.json 需要创建**；`config` 卷中的文件首启自动生成。以下步骤仅供希望预先固定目录结构、或手工预置全局过滤模板时使用。

1. 创建目录：`mkdir -p /youdir/config`
2. 预置 `admin_config.json`（可省略——`auth_key` 留空或填 `CHANGE_ME` 时首启自动随机生成并写回，启动日志可见；之后建议在管理网页修改，热更新无需重启）：

   ```bash
   cat > /youdir/config/admin_config.json << 'EOF'
   { "auth_key": "CHANGE_ME" }
   EOF
   ```

3. 预置 `filter_rules.json` 全局模板（结构见上方「filter_rules.json 结构」）
4. 在 docker-compose.yml 中补上四个挂载与 `environment`（见 [快速开始](#-快速开始)）：

   ```yaml
   volumes:
     - /youdir/config:/home/downloader/config
     - /youdir/user:/home/downloader/user
     - /youdir/temp:/home/downloader/temp
     - /youdir/downloads:/home/downloader/downloads
   ```

5. `docker-compose up -d --build` 重启容器

> `auth_key` 存于 admin_config.json（管理网页可热更新）；系统级开关（`URL_PREFIX`/`API_PORT`/`SSRF_PROTECTION`/`MAX_CONCURRENT_TASKS`/`MAX_TOTAL_RUNNING`/`SAME_VIDEO_BY_FILENAME`/`DATABASE_URL`）仅通过环境变量注入，普通管理员无权修改。调试模式既不是环境变量也不是配置项：容器内 `debug yes`（`debug y`）即时开启详细日志、`debug no` 关闭、`debug show` 查看，为纯运行时状态（SIGUSR1/SIGUSR2 切换），不写文件、重启恢复默认关闭。

## 🐳 Docker 管理命令

```bash
docker-compose up -d --build   # 构建并启动 / 更新镜像后重建（数据保留）
docker-compose restart         # 重启容器
docker-compose down            # 停止容器
docker exec -it catdock bash   # 进入容器
docker logs catdock            # 查看日志
docker logs -f catdock         # 实时跟踪
docker logs --tail 200 catdock # 最近 200 行
```

## 🧰 容器内命令行工具

> **命令别名**：镜像构建时在 `/usr/local/bin`（全局 PATH）创建软链，两种写法完全等价——`adminctl`/`actl`、`userctl`/`uctl`、`banip`/`bip`、`debug`/`dbg`。
>
> **缩写规则**（四个工具统一）：主缩写 = `-` + 子命令首字母，同一字母在所有工具中含义相同（`-a`=add、`-d`=del、`-p`=password、`-b`=ban、`-u`=unban、`-l`=list、`-s`=show、`-y`=yes、`-n`=no）；次缩写仅限 shell 惯用词 `ls`（列出）/`rm`（删除）/`pw`（密码）；`debug` 另保留无横杠 `y`/`n`/`s` 历史兼容写法。

### adminctl — 管理员账户管理

```bash
docker exec -it catdock adminctl add <用户名>        # 创建管理员（交互式输入密码）
docker exec -it catdock adminctl password <用户名>   # 重置管理员密码（该账户全部令牌失效）
docker exec -it catdock adminctl del <用户名>        # 删除管理员（至少保留一个管理员）
docker exec -it catdock adminctl list                # 列出全部用户（用户名/角色/状态/创建时间）
```

- 首启自动创建默认管理员 `admin`（14 位随机初始密码，仅在启动日志显示一次，请尽快登录修改）
- 管理员账户的改密与删除只能通过本 CLI 完成（管理网页仅支持添加管理员，见「用户管理」）；非管理员账户使用本命令会报错并提示改用 `userctl`

**子命令缩写**：`add=-a`、`del=-d/rm`、`password=-p/pw`、`list=-l/ls`（例：`actl -l` 等价于 `adminctl list`）

### userctl — 下载用户管理

```bash
docker exec -it catdock userctl add <用户名>        # 创建下载用户（交互式输入密码）
docker exec -it catdock userctl password <用户名>   # 修改密码（该用户全部访问令牌立即失效）
docker exec -it catdock userctl del <用户名>        # 删除用户（配置/缓存/成品三个目录一并删除）
docker exec -it catdock userctl ban <用户名>        # 禁用用户（无法登录，已有令牌立即失效）
docker exec -it catdock userctl unban <用户名>      # 解禁用户
```

- 用户名规则：仅字母+数字、不能为纯数字、字母字符不少于 4 位、长度不超过 32 字符
- `ban`/`unban` 为可逆禁用：被禁用户密码正确时返回 403「账号已被禁用」，且**不计入**封禁失败计数
- `ban`/`del`/`password` 不能作用于管理员账户（请改用 `adminctl` 命令）；下载用户可全部删除
- 以上操作也可在管理网页 `/{prefix}/admin.html` 中完成（管理员账户除外：网页仅可添加管理员，改密/删除需用 `adminctl`）

**子命令缩写**：`add=-a`、`del=-d/rm`、`password=-p/pw`、`ban=-b`、`unban=-u`（例：`uctl -b alice` 等价于 `userctl ban alice`）

### banip — IP 封禁管理

> 以下操作也可在管理网页 `/{prefix}/admin.html` 的「IP 封禁管理」卡片完成（查看/封禁/解封，校验 IPv4/IPv6 合法性）。CLI 仅作为容器内应急通道，尤其当管理员自身 IP 被误封导致网页无法访问时使用。

```bash
docker exec -it catdock banip add <IP地址>         # 手动封禁（永久，需 banip del 解除）
docker exec -it catdock banip del <IP地址>         # 解封（同时清零失败计数与阶梯升级计数）
docker exec -it catdock banip show                 # 查看封禁列表（区分临时/永久/手动）
```

自动封禁为分级机制（计数窗口均为 10 分钟）：

- **IP 级**（AUTH_KEY 错误、用户不存在、无效令牌）：累计 **10** 次 → 第 1 次触发临时封禁 30 分钟（`自动封禁(临时)`，到期自动解封并清零计数），解封后再次触发升级为永久封禁（`自动封禁(永久)`，仅 `banip del` 可解除）
- **账号级**（用户存在但密码错误）：累计 **5** 次 → 临时**锁定该账号 30 分钟**（以最近一次错误尝试为起点计算，锁定期内继续输错会顺延；到期自动解锁，不写禁用状态、不影响已签发令牌的会话）
- URL 前缀错误返回 404 **不**计数；账号已禁用导致的 403 不计数；认证成功自动清零该 IP 与该账号的计数

**子命令缩写**：`show=-s/ls`、`add=-a`、`del=-d/rm`（例：`bip -s` 等价于 `banip show`）

### debug — 调试模式开关

调试模式为**纯运行时开关**：即时生效、不写任何配置文件、不需要重启容器，容器重启后恢复默认关闭。

```bash
docker exec -it catdock debug yes      # 开启调试模式（输出类型探测/命令执行/任务ID/路径等详细过程日志）
docker exec -it catdock debug no       # 关闭调试模式（仅输出关键下载结果）
docker exec -it catdock debug show     # 查看当前状态（yes/no 可简写为 y/n）
```

- 原理：命令扫描 `/proc` 找到运行中的服务进程，发送 SIGUSR1（开启）/ SIGUSR2（关闭）信号切换，状态记录在 `/tmp` 运行时文件中
- 调试模式下日志量显著增加，排查完问题建议执行 `debug no` 关闭

**子命令缩写**：`yes=-y`、`no=-n`、`show=-s`（兼容无横杠 `y`/`n`/`s`；例：`dbg -y` 等价于 `debug yes`）

- 不带参数执行 `debug`（或 `debug --help`）显示用法帮助

## 🛠️ 故障排查

### 断电 / 宿主机重启后无法下载

catdock 针对该场景已内建四重处理：启动时清空各用户 `failure.log` 允许重试失败 URL、按 `user/<用户名>/tasks.json` 自动恢复断电前任务（分片保留、断点续传）、启动前等待网络就绪、下载过程网络中断自动重试（指数退避）。若仍然无法下载：

```bash
docker logs --tail 50 catdock          # 1. 确认网络检测与失败日志清空是否正常
docker-compose restart catdock         # 2. 重启容器（触发完整恢复流程）
rm /youdir/user/<用户名>/tasks.json     # 3. 仍无改善时清空该用户任务列表后重启
docker-compose restart catdock
```

### 开机后容器报 "Temporary failure in name resolution"

**原因**：Docker 守护进程通常在宿主机 DNS（如 `systemd-resolved`）完全就绪前就随 `restart: always` 启动了容器，容器启动时复制的 `/etc/resolv.conf` 还不完整，导致域名解析失败；手动重启容器时 DNS 已就绪，于是恢复正常。

**解决**：在 `docker-compose.yml` 中用 `dns` 字段显式指定上游 DNS（示例已含阿里 / 114 / 腾讯），Docker 直接下发这些服务器而不依赖宿主 `resolv.conf`，从根本上避免时序问题；改完需 `docker compose up -d --force-recreate` 重建容器生效。

```yaml
dns:
  - 223.5.5.5       # 阿里 DNS
  - 223.6.6.6       # 阿里备用
  - 114.114.114.114 # 114 DNS
  - 119.29.29.29    # 腾讯 DNS
```

```bash
docker exec catdock cat /etc/resolv.conf   # 验证：应见 nameserver 127.0.0.11（Docker 内置解析器）
docker exec catdock getent hosts baidu.com # 自定义网络的 127.0.0.11 属正常，你指定的 DNS 是其上游
```

### 接口返回 403 Forbidden

逐一检查：

- **Bearer 令牌**：是否过期（2 小时）或已被吊销（退出 / 改密码 / 删用户 / 禁用用户 / 更换 AUTH_KEY 后全部失效），失效后重新调用 `POST /{prefix}/login`
- **第一层 `key`**：是否与 admin_config.json 当前 `auth_key` 一致（见管理网页「服务器配置」或启动日志）
- **第二层 `user`/`password`**：用户是否已创建（管理员或 `userctl add`），密码是否为该用户创建/改密时设置的值
- **账号被禁用**：提示「账号已被禁用」时联系管理员解禁（`userctl unban` 或网页）；也可能是 10 分钟内密码错误 5 次触发的账号级临时锁定 30 分钟（到期自动解锁，无需手动解禁）。此类 403 不计入 IP 封禁
- **权限不足**：管理接口（`/admin/*`、`/reload`）仅管理员可用
- **凭证走 URL 查询参数**：`key`/`user`/`password` 出现在 URL 中直接返回 403

### 端口不通 / 卡在「仍在等待网络就绪…」

- 确认 `API_PORT` 端口（compose 示例为 5000，未设置时默认 8080）未被占用、防火墙已放行，且容器内服务已正常启动（`docker logs catdock`）
- 启动时网络检测最长等待 10 分钟，期间不会开始监听；持续超时请检查宿主机公网可达性、宿主防火墙是否放行 Docker 出站流量、以及 `dns` 字段指定的 DNS 是否可用
- 即使超时容器也会继续启动，下载过程中自动重试

## 📝 注意事项

1. **端口与前缀**：生产环境建议通过 `API_PORT` 改端口；`URL_PREFIX` 为必填且所有接口（含 `/health`）都必须带前缀，变更会改变访问地址，故不建议生产环境变动
2. **配置生效方式**：每用户过滤规则与全局过滤模板在网页保存即生效；手工改过宿主机上的 `admin_config.json` / `filter_rules.json` 可调 `POST /{prefix}/reload` 热加载（`auth_key` 也可直接在管理网页改，立即生效并全员重新登录）；系统级环境变量不随 reload 生效，需 `docker-compose up -d` 重建容器
3. **认证**：两层认证（`AUTH_KEY` + 用户名/密码）缺一不可；推荐 `POST /{prefix}/login` 换 2 小时令牌后走 `Authorization: Bearer`，凭证不支持通过 URL 查询参数传递（否则 403）
4. **下载参数**：部分站点必须带 `referer` 与 `cookie` 才能下载，请确保猫抓正确捕获；建议猫抓 2.3.8+（支持 `${cookie}` 标签）
5. **输出格式**：逐任务选择 MP4/MKV（网页下拉框或请求体 `format`，默认 MP4），完成后自动封装
6. **任务与去重**：任务按用户存入 `user/<用户名>/tasks.json`，重启自动恢复并续传；同一用户的同一 URL 不重复下载，不同用户互不影响
7. **并发与限流**：每用户默认最多 20 个任务同时下载（`MAX_CONCURRENT_TASKS`），超出进入本人 FIFO 队列（位次可在网页查看并一键置顶），全局总和受 `MAX_TOTAL_RUNNING`（默认 50）约束；每 IP 60 秒内最多 60 次请求，超限 429
8. **SSRF 防护**：默认启用并拦截内网地址；如需下载内网 / Docker 网络资源，设 `SSRF_PROTECTION=false`
9. **调试模式**：容器内 `debug yes` 即时开启详细日志（`debug no` 关闭、`debug show` 查看），运行时开关不写配置、重启恢复关闭
10. **时区**：容器内所有日志与时间统一北京时间（UTC+8 / Asia/Shanghai）

## ❓ 常见问题 FAQ

**Q: 断电重启后容器长时间卡在等待网络就绪？**
A: 宿主机断电重启后网络服务需要时间初始化，容器会主动检测以免盲目下载。最长等待 10 分钟，超时后仍会正常启动服务。

**Q: AUTH_KEY 在哪里配置？可以随时改吗？**
A: 存于 admin_config.json 的 `auth_key`：首启若为空或 `CHANGE_ME` 会自动生成 14 位随机密钥（大小写字母 + 数字 + `!@#$%^&*` 符号）写回文件，并在启动日志打印一次。修改方式：管理员登录管理网页「服务器配置」点「随机」生成并保存（输入框只读，不支持手填），立即写回生效——**含管理员在内全员令牌吊销**，所有人用新 KEY 重新登录即可，用户密码无需改动、不用重启容器。改完记得同步更新猫抓请求体里的 `key`。`URL_PREFIX` 仍只走环境变量以保证访问地址恒定。

**Q: 默认管理员账户是什么？**
A: 首启自动创建管理员 `admin`，密码为 14 位随机串，仅在启动日志显示一次（`docker logs catdock`），请尽快登录修改。管理员登录即进入管理控制台，可添加用户/管理员、删除下载用户、重置密码、禁用用户、热更新 AUTH_KEY、编辑全局过滤模板、导出日志；管理员自身的改密与删除只能在容器内用 `adminctl password/del`。

**Q: 如何禁止某个用户登录？**
A: 管理网页点「禁用」，或容器内 `userctl ban <用户名>`：其已签发令牌立即失效，之后即使密码正确也返回 403「账号已被禁用」（不计入 IP 封禁）；`userctl unban` 或网页「解禁」恢复。另注意 10 分钟内密码错误 5 次会触发账号级临时锁定 30 分钟，到期自动解锁，无需手动解禁。

**Q: 如何修改输出格式？**
A: 输出格式是逐任务参数，没有全局开关：网页新建下载时用格式下拉框选 MP4/MKV，API 调用在请求体加 `"format": "mp4"`（或 `"mkv"`），不传默认 MP4，已有任务不受新任务影响。

**Q: 容器会自动重启吗？**
A: compose 已配 `restart: always`，崩溃或宿主重启后自动拉起；服务提供 `/{prefix}/health` 接口，可自行加 Docker `healthcheck` 或接外部监控做更完善的自愈。

**Q: 可以在容器内直接执行 N_m3u8DL-RE 吗？**
A: 可以，容器内 `/home/downloader/N_m3u8DL-RE` 为 Linux amd64 版本。

## 📄 许可证

本项目基于 [木兰宽松许可证，第2版](http://license.coscl.org.cn/MulanPSL2) 开源。

## 🙏 致谢

- [N_m3u8DL-RE](https://github.com/nilaoda/N_m3u8DL-RE) - 📥 核心下载工具
- [FFmpeg](https://ffmpeg.org/) - 🎬 视频处理工具
- [猫抓插件](https://cat-catch.94cat.com/) - 🔌 浏览器资源嗅探插件

## 🏷️ 版本规则

两条轨独立演进，均遵循 **PEP440**；日期段与序号段不补零（PEP440 会剥离前导零，统一写规范形式），Git 标签与版本号同串并加 `v` 前缀（如 `v26.12.1`）。版本号只由 `sh/bump_version.sh` 维护，不手写。

**网页（日期轨）**：唯一来源 `web/VERSION`，格式 `YY.MM.DD[{a|b|rc}N][.postN]`

| 写法 | 含义 | 排序 |
| --- | --- | --- |
| `26.12.1a0` | 当日 alpha，序号从 0 递增（a0 / a1 …） | 最低 |
| `26.12.1b0` / `26.12.1rc0` | 当日 beta / 候选版 | 依次升高 |
| `26.12.1` | 当日正式版（无后缀） | 高于 rc |
| `26.12.1.post0` | 当日正式版之后的小修补 | 高于正式版 |

- banner、管理端顶栏、「服务信息」卡片、`GET /{prefix}/config` 均展示该值；登录页不显示版本号
- 同日阶段顺序固定为 a → b → rc → 正式 → post，不允许回退，每次改动必须严格大于当前值

**Android（语义轨）**：唯一来源 `Android/VERSION`，格式 `X.Y.Z[{a|b|rc}N][.postN]`

- `versionName` 直接取文件原文；`versionCode` 由 `(X*10000 + Y*100 + Z) * 1000 + 阶段*100 + 序号` 自动推导（a → 100+N、b → 200+N、rc → 300+N、正式 → 400、post → 500+N），随版本单调递增
- 约束 `X ≤ 209`、`Y` / `Z` / `N ≤ 99`；格式不合规时 Gradle 直接构建失败，避免版本号漂移
- 登录页展示 `Android v<版本号>`；个人页展示服务端 `/config` 返回的网页版本号，两者语义区分

**常用命令**（只写对应 VERSION 文件，不改 README、不建标签）：

```bash
sh/bump_version.sh --check                 # 校验两条轨的版本号格式
sh/bump_version.sh web                     # 当天正式版；当日已有正式版时提示改用 --post
sh/bump_version.sh web --pre a             # 26.12.1a0 → a1 → a2
sh/bump_version.sh web --post              # 26.12.1 → 26.12.1.post0
sh/bump_version.sh android patch           # 1.2.5 → 1.2.6
sh/bump_version.sh android minor --pre rc  # 1.2.6 → 1.3.0rc0
sh/bump_version.sh android --post          # 1.2.6 → 1.2.6.post0
```

加 `--dry-run` 只预览不落盘；`--help` 查看完整用法。

## 📋 更新日志

### Android 1.2.6

**变更**

- 🏷️ 版本号改由 `Android/VERSION` 派生（PEP440）：`versionName` 取文件原文、`versionCode` 自动推导，`build.gradle.kts` 不再手写版本
- 版本号 1.2.5 → 1.2.6（versionCode 15 → 10206400）

### 网页 26.12.1

**变更**

- 🏷️ 版本号规则改为 PEP440 双轨：网页 `YY.MM.DD[{a|b|rc}N][.postN]`（`web/VERSION`），Android `X.Y.Z[{a|b|rc}N][.postN]`（`Android/VERSION`，`versionName` / `versionCode` 由该文件派生）；新增 `sh/bump_version.sh` 统一维护，`build.gradle.kts` 不再手写版本

### 网页 26.11.7

**新增**

- 🎨 主题色板由四套扩展为八套：新增瑞士国际主义、极光玻璃、粘土拟态、粗野主义，每套主题有专属标题字体、装饰线、背景纹理、进度条形态与按钮手感，切换主题不产生布局位移
- 🐱 顶栏「主题色」菜单前的图标改为八只专属配色猫，各自对应一套主题
- ✨ 主题化动效层：按钮与「输出格式」胶囊按各主题语言给出不同悬停/按下手感，只使用 `transform`、`opacity` 与静态阴影，保证动画顺滑

**变更**

- 「输出格式」胶囊改为单滑块实现：一个滑块连续滑到另一侧并渐换文字颜色，八套主题全部取消硬切与 `steps()` 步进
- 账号默认主题的后端白名单同步扩展为八个主题 id

**修复**

- 粗野主义暗色下选中项与主按钮因主色为近白而出现「白字压白底」，改为深色文字

### Android 1.2.5

**新增**

- 👆 播放页双击画面暂停 / 继续播放；单击显示 / 隐藏控制层会在双击判定窗口结束后执行，避免双击时控制层反复闪烁

**变更**

- 版本号 1.2.4 → 1.2.5（versionCode 14 → 15）

### 网页 26.11.6

**变更**

- 广告关键字、文件名过滤主视图均由最多 2 行收拢为 1 行，超出内容进入「+N」弹窗

**修复**

- 高级选项展开时提升新建任务卡片层级，避免悬浮面板被后方服务信息卡遮挡
- 修正弹窗关闭图标路径，并统一设置 20 × 20 尺寸，确保各弹窗正常显示

### Android 1.2.4

**新增**

- 🪟 画中画（悬浮窗）播放：播放页右上角新增悬浮窗按钮，进入后收起控制层只留视频画面，小窗内继续播放；返回应用自动恢复控制层（Android 8.0+）
- 🎨 弹窗关闭按钮统一：所有弹窗改用右上角 X 图标，去掉底部文字按钮，与管理端一致

**变更**

- 版本号 1.2.3 → 1.2.4（versionCode 13 → 14）

### 网页 26.11.5

**变更**

- 预览播放器、通用弹层、过滤规则弹窗统一改用右上角 X 关闭按钮
- 聊天输入框底部间距微调

### 网页 26.11.4

**新增**

- ▶️ 边下边看预览改用自定义播放器（不再使用浏览器原生控制条）：播放/暂停、进度拖动、当前/总时长、倍速菜单（0.5x / 0.75x / 1x / 1.25x / 1.75x / 2x）、静音与音量竖条、画中画、全屏
- 📱 播放器移动端适配：窄屏压缩控制条间距与按钮尺寸；全屏时控制条吸附底部，视频不再被压扁

### 网页 26.11.3

本轮为全项目漏洞排查后的集中修复，未新增功能。

**修复**

- 🛡️ 安全：SSRF 防护关闭时仍强制只允许 http/https（此前可提交 `file://` 读取容器内配置与数据库）；重定向预检在跟随满 5 跳后补校验最终落点；日志脱敏补上 URL userinfo（`user:pass@host`）
- 📥 下载完整性：直链仅 `curl` 返回 0 才发布成品，`rc=33`（服务器不支持 Range）删除残片后重下，其余非零码保留 `.part` 断点续传；m3u8 非零退出码不再因暂存区存在源文件就判成功；跨文件系统发布失败时保留源文件并返回失败，不再「成品没落地却记成功」
- 🔀 并发：任务插入前在 `tasks_lock` 内按同用户 URL 与目标成品二次查重（消除 `classify_video_url` 最长约 25 秒的探测窗口）；新增 worker 代次标记，暂停后立即恢复不会再出现两个 worker 同时写同一个 `.part`，旧 worker 在退避 `sleep` 醒来后能发现已被接替并退出
- 🧹 合成阶段响应暂停/删除：转封装前后校验任务状态，不再把暂停中的任务记成功、不再把已删除任务的成品重新发布到下载目录
- 📦 长标题跨盘发布：临时文件改用短随机名，245 字节成品名不再因临时名额外 13 字节触发 `ENAMETOOLONG`
- 💬 聊天：整档删除阈值改为「总量超过上限」才删，修掉 2001 条被连续削到只剩十几条；聊天导出叠加当前账号的「清除聊天记录」水位
- 🖥️ 前端：令牌续期后预览 HLS、播放位置回写与日志导出统一实时读取 `localStorage` 令牌（页面停留超过 2 小时不再 403）；登录页兼容 base64url JWT（用户名含中文时不再误判损坏并登出）；广告拦截提示恢复 `block` 专用样式；首屏不再并发两个 `/tasks` 请求
- 🛑 关闭流程：信号处理改为另起线程执行 `shutdown()`（消除 `serve_forever` 主线程自锁），entrypoint 改用 `exec` 启动 Python，`docker stop` 的 SIGTERM 可直达服务进程
- 🗂️ 杂项：同 `saveName` 写同一成品的冲突拦截；任务落盘临时变量未初始化导致的 `UnboundLocalError`；预览元数据首元素类型异常；`.copy` 去重前缀误判（`a.copycat` / `a.copycat2`）；banner「下载用户」不再把管理员计入

### Android 1.2.3

**新增**

- 🎨 播放页控制层改版：顶栏/底栏改为黑色渐变悬浮层，去掉玻璃底板与渐变光晕，图标文字统一白色；播放键缩为 44dp，进度条改细，画面遮挡更少
- ⏩ 倍速档位补充 1.75x（1.0 / 1.25 / 1.5 / 1.75 / 2.0），菜单改为右下竖排、选中项带勾
- 👆 长按快进提升为 3x（原 2x），改为右上角小徽标提示，不再占据画面中心
- 💡 手势提示落位：亮度贴左边缘、音量贴右边缘、其他提示顶部居中；横向定位只显示「目标时间 ±差值」

**变更**

- 版本号 1.2.2 → 1.2.3（versionCode 12 → 13）

### Android 1.2.2

**修复**

- 🔁 任务轮询改为可取消的协程：快速切换 Tab 不再叠加多个 4 秒轮询循环
- 🔐 过滤规则页鉴权失效时置错误并禁用保存，不再用空配置覆盖服务端已有规则
- 💬 发送消息不再抬高轮询水位：id 更小的他人消息不会被永久跳过；发送失败保留输入内容
- 🚪 401/403 按服务端提示区分：`需要管理员权限`、`目标用户不存在` 等业务拒绝不再误登出；切号后旧账号在途 403 不会清掉新账号令牌
- 🔒 令牌改用 Android Keystore 加密落盘（与 `AUTH_KEY`/密码同一基线），旧版明文令牌下次写入自动迁移
- 📝 聊天轮询随主界面常驻（未读红点不必先打开聊天 Tab）；上翻历史时不被新消息拽回底部；播放到结尾不再把 `duration` 存成断点
- 🔊 播放器接管音频焦点（来电/其他应用抢占时暂停），进入后台自动暂停
- 🧹 日志/聊天导出写盘移到后台线程；日期输入改用文本键盘（数字键盘打不出 `-`）
- 🌐 明文流量策略移入 `networkSecurityConfig` 统一管理（服务器地址由用户填写，仍需允许局域网 HTTP）
- 版本号 1.2.1 → 1.2.2（versionCode 11 → 12）

### 下载内核（暂存区与原子发布）

**新增**

- 🧩 下载暂存区：合并后的 `.ts` 与转封装 `*.part` 统一落在 `temp/<用户名>/.staging/<任务名>/`，下载目录不再出现这些中间文件；缓存与下载目录跨文件系统时自动回落到 `downloads/<用户名>/.staging` 并写入 `.ignore` / `.plexignore` / `.nomedia`
- ⚛️ 原子发布：转封装 / 直链下载通过体积校验后 `os.replace` 到成品路径，成品文件名下不会出现半成品
- 🏷️ 合成阶段标记：转封装期间任务带 `stage: "muxing"`，网页与 Android 徽章显示「合成中」

**变更**

- 直链下载改写入 `<成品名>.part`，旧版留在成品名的半成品自动迁移为 `.part` 继续断点续传
- 启动时迁移旧版 `downloads/<用户名>/.staging` 到缓存目录并删除空目录；恢复流程优先扫描暂存区，兼容旧版下载目录残留
- 删除任务时连同暂存目录（含旧版残留）一并删除；完成任务整目录清理，未完成任务只删 `.part`、保留 `.ts` / `.mux.mp4` 供直接重新合成

**修复**

- 超长任务名不再下载失败：任务名净化后按 UTF-8 字节截断到 245 字节（预留 `.part` 等后缀空间，避免触碰 255 字节目录项上限），截断不切断多字节字符；此前超长标题会因暂存区半成品名过长抛 `ENAMETOOLONG` 导致任务直接失败

### Android 1.2.1

**新增**

- ⏩ 播放器倍速菜单：1.0x / 1.25x / 1.5x / 2.0x 四档，选中项高亮
- 👆 全屏手势：按住 350ms 临时 2x 快进（松手恢复所选倍速）、左半屏上下滑调亮度、右半屏上下滑调音量、横向滑动按整段约 1/4（60 秒–10 分钟）粗定位进度；操作结果以居中玻璃 HUD 提示，松手才实际跳转
- 🏷️ 登录页显示当前 Android 版本号

**变更**

- 全屏画面由 `RESIZE_MODE_ZOOM` 改为 `RESIZE_MODE_FIT`，完整适应不裁剪，上下边缘不再被切掉
- 任务徽章在转封装阶段显示「合成中」，与网页端一致
- 版本号 1.1.3 → 1.2.1（versionCode 9 → 11）

**修复**

- 离开播放页时还原亮度覆盖，避免整个应用窗口停留在手势调暗的亮度
- 手势被系统取消（来电 / 切后台）时退出临时 2x，倍速不会卡在 2x

### 网页 26.11.2

**变更**

- 🏷️ 任务徽章新增「合成中」：下载结束、转封装进行中（`stage: "muxing"`）时由「下载中」切换，与 Android 保持一致

### 网页 26.11.1

**新增**

- 🔦 登录页重设计为「极光 + 玻璃」单卡布局：4 层色带 + 双层粒子的固定深色背景（只跑 `transform` 动画，`prefers-reduced-motion` 下定格），居中一张玻璃登录卡，卡内 logo + `CatDock` + `控制台`
- 👁️ `AUTH_KEY` 与密码框带明文切换按钮（44×44 触摸目标），输入框 52px 高、16px 字号（iOS 聚焦不自动放大）
- 📱 移动优先逐级增强：安全区留白，横屏矮屏（844×390 一类）自动把品牌改横排并压缩字段间距，整卡落进首屏

**变更**

- 登录页不再显示版本号，也不再参与主题/亮暗切换（`data-static-theme` 固定外观）
- 玻璃模糊从卡片本体移到 `::before` 伪元素、入场动画不再残留合成层：修掉 Windows 125%/150% 缩放倍率下登录页文字整体发虚
- 控制台两页统一尺寸档位与留白（顶栏实底、单行控件 36px / 触控 44px / 多行 96px、卡片 16/24 留白、阴影四档），并按 ≥4.5:1 对比度纪律调深像素风与复古风的灰字、橙字
- 🎨 网页图标统一为内联 SVG：成功 / 失败 / 加载中 / 拦截 / 警告及任务用户名不再使用 emoji，提示条与空状态图标随主题着色；`web/svg` 素材按 brand / common / button / card / info / status 重新分类，并与三页 symbol 一一对应

### Android 1.1.3

本轮为 Android 端整体视觉与交互重设计（「极光玻璃 Aurora Glass」），功能集合与后端 API 契约不变。

**新增**

- 🌌 极光背景渲染层：四层色带（青 / 紫 / 品红 / 绿）按 18·24·30·36 秒错速漂移，位移与透明度只在 `graphicsLayer` 内改（不触发重组），位移幅度 ≤6%；Android 12+ 用系统模糊，低版本降级为高透实色玻璃
- ▶️ 播放器自绘控制层：关掉 ExoPlayer 原生控制器，视频全出血、上下各叠一条玻璃控制条——上条为返回 / 标题 / 实时下载进度 / 全屏，下条为 56dp 极光渐变播放钮、44dp 高可拖动进度条与 `当前 / 总时长`；缓冲中转圈、出错显文案，500ms 轮询驱动进度
- 🧭 运维页 bento 仪表盘：2×2 统计格（用户 / 正常 / 已禁用 / IP 封禁，全部取自现有 users 与 bans 快照，不虚构接口）+ 五个入口格（用户管理、IP 封禁、服务器配置、过滤规则、日志导出），子功能页独立成屏、顶部带返回条
- ⚡ 任务页单行快捷输入格：粘贴链接直接按默认 mp4 提交，右侧「更多」打开完整新建任务弹窗并把链接带进去
- 🧲 底部导航改为悬浮玻璃胶囊（左右/下各 16dp 悬浮，极光从四周透出），选中态加 3dp 极光渐变指示条、图标按渐变染色
- 💬 自己的聊天消息改极光渐变底白字气泡，他人消息用不透明卡片底，保证文字不透背景

**变更**

- 🎨 主题由「亮 / 暗双主题」收敛为单套「晨雾极光」浅底色板：删除暗色暖乌木底与 `AppearanceStore` 的「跟随系统 / 亮 / 暗」偏好，App 固定浅底、不跟随系统暗色，状态栏图标固定深色；色板与配置表仍按 420ms 整体插值，零位移零重排
- 尺寸档位重定：卡片圆角 16dp → 20dp、控件 14dp、弹片 28dp（新增档位），栅格 gap 12dp → 14dp、模糊 20 → 22dp、边缘光晕 6 → 8dp、主按钮光晕由关闭改浅底弱光晕 0.35；触控热区 ≥48dp，任意滚屏位置玻璃叠层 ≤3 层
- 聊天页极光背景压暗至 55%（文字密度最高的一页，可读性优先）；任务页不再放 Hero 概览格，首屏全部让给任务列表
- 任务列表进度条流动动画只在 `running` 任务开启，排队 / 暂停 / 完成静止；空态改贴输入格下方，不再把首屏裂成上下两段空白
- 「我的」页头像加极光渐变光环，退出登录独立成一张危险格防误触；登录卡与账号选择页统一 ≤420dp 宽，两页互跳不产生宽度跳变
- 版本号 1.0.4 → 1.1.3（versionCode 5 → 9）

**修复**

- 过滤规则编辑器嵌进「我的」页的可滚动容器时，`LazyColumn` 因无限最大高度直接抛 `IllegalStateException`（编辑器改为普通 `Column`，滚动统一交给外层）
- 播放器无法拖动进度、横屏全屏时画面被信箱黑边挤压（现 `RESIZE_MODE_ZOOM` 撑满 + 控制条 3 秒无操作自动隐藏）

### Android 1.0.4

**新增**

- 👥 账号选择页：启动时先展示本机已记录的账号（可选「新用户登录」）；令牌仍有效则直接进主界面，无记录账号才落回登录表单
- 账号列表超出屏幕可滚动，每个账号带状态徽章（已登录 / 记住密码 / 需密码）
- 🔑 登录成功即自动记住服务器地址、`AUTH_KEY`、密码与账号，无需勾选；令牌失效在账号列表点一下即静默重登

**变更**

- 删除账号统一收进「我的 → 切换账号」，账号选择页只负责进入
- 「令牌失效自动重登」改为「持有失效令牌时回账号列表、点账号即用本地加密密码重登」
- 登录页与账号选择页统一布局：页头 logo 玻璃格 + `catdock` 标题、内容垂直居中、卡片 / 按钮间距一致
- 账号选择页页头使用新的账号卡图标，登录页去掉「容器下载控制台」副标题

**修复**

- 从账号选择页「新用户登录」或「我的 → 添加新账号」进入登录页后点返回，会闪一下预填好的登录表单再跳转（现在直接返回上一页）
- 返回按钮文案按来源显示：「返回账号列表」/「返回」

### Android 1.0.1

**新增**

- 🔐 加密保存 `AUTH_KEY` 与密码（Android Keystore AES-256-GCM，密钥不可导出、不随备份外流），令牌失效后自动静默重登

**变更**

- 登录页自动回填服务器完整链接、前缀、用户名、`AUTH_KEY` 与密码
- 修改密码 / 热更新 `AUTH_KEY` 后同步本地保存的凭据，避免下次重登使用失效凭据
- 登录页字段按账号维度记忆，令牌续期或会话刷新不再清空正在输入的内容

**修复**

- 切换网络或长时间后台导致令牌失效后，需要重新输入账号、密码与 `AUTH_KEY`（根因：令牌为空时账号信息被一并丢弃，登录页预填失效）
- 主动退出 / 删除账号时未清除本地加密凭据，存在异常自动重登的风险

### Android 1.0.0

**新增**

- 📱 原生 Android 客户端首发（Kotlin + Jetpack Compose，包名 `com.catdock.app`）：登录、任务提交与管理、暂停 / 恢复 / 删除 / 置顶、m3u8 预览播放、聊天室、过滤规则、管理员运维面板、多账号切换、四套主题 × 亮暗模式

