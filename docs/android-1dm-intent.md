# CatDock 安卓端兼容 1DM / 1DM+ 下载接口 评估

> 评估对象：1DM+ 20.0（包名 `idm.internet.download.manager.plus`，versionCode 30257，targetSdk 35）
> 数据来源：用户提供的安装包 `IDMpjb.apk` 清单实测 + 1DM 官方 FAQ 公开的 intent 用法
> 结论：**部分可行**。可直接兼容「分享到下载器」与自定义 scheme；但 1DM 官方 intent 若写死 `package=idm...`，CatDock 无法被唤起。

---

## 1. 目标

其他 App 或网页触发「用 1DM 下载」时，CatDock 能作为目标被选中并直接入库下载，用户无需安装 1DM。

## 2. 1DM+ 实际对外接口（APK 清单实测）

### 2.1 自定义 scheme（被 App / 网页直接调用）

`idm.internet.download.manager.Downloader`（`exported=true`）：

| 项 | 值 |
| --- | --- |
| action | `android.intent.action.VIEW` |
| category | `DEFAULT`、`BROWSABLE` |
| scheme | `1dmdownload`、`idmdownload` |

官方 FAQ 给出的调用形式：

```
intent:{下载直链}#Intent;package=idm.internet.download.manager.plus;scheme=idmdownload;S.title={文件名};end
```

注意：`package=` 会把 Intent 的目标包限定为 1DM，CatDock 包名不同，**无法接收这类链接**（详见 §5.1）。

### 2.2 分享面板（兼容性最好）

`idm.internet.download.manager.UrlHandlerDownloader`（activity-alias，`exported=true`，priority 860/1000）：

| action | 过滤条件 |
| --- | --- |
| `SEND` | `mimeType=*/*` |
| `SENDTO` | `mimeType=*/*` |
| `VIEW` | `http/https` + `video/*`、`application/vnd.apple.mpegurl`、`application/dash+xml`、`application/mp4` 等 |
| `VIEW` | `magnet:` |
| `VIEW` | `file/content` + `*.torrent`、`application/x-bittorrent` |

即用户在任何 App 里「分享 → 1DM」或点击视频链接时，1DM 会出现在候选列表。

### 2.3 其它

- 广播/动作：`idm.internet.download.manager:action_start_all` 等（1DM 内部/自动化用途，非下载入库接口）。
- 内置浏览器（`acr.browser.lightning.*`）：可嗅探网页中的 m3u8/mp4 后再下载，这是 1DM 的核心能力之一。

## 3. 关键结论

1. **接收链接**：可完全对齐 1DM 的分享入口（`SEND`/`SENDTO`/`VIEW`）。
2. **自定义 scheme**：可注册 `1dmdownload` / `idmdownload` 并解析 URL，但见 §5.1 的包名限制。
3. **真正下载**：CatDock 服务端已有 `/download` 接口（`url`、`saveName`、`referer`、`cookie`、`userAgent`、`format`），由 N_m3u8DL-RE 处理 m3u8 与直链，无需在手机端重建下载引擎。
4. **能力缺口**：1DM 的网页嗅探依赖其内置浏览器；CatDock 无内置浏览器，无法自动从网页里「抓」出 m3u8，只能接收外部传入的直链。

## 4. 建议方案（组合）

### 4.1 接入层

| 入口 | 优先级 | 说明 |
| --- | --- | --- |
| `ACTION_SEND`（`text/plain`、`*/*`） | P0 | 分享面板出现「CatDock」，从文本中提取 http(s) 链接 |
| `VIEW` + scheme `idmdownload` / `1dmdownload` | P0 | 兼容 1DM 风格链接（不带 package 时有效） |
| `VIEW` + `catdock://download?url=` | P1 | 自有 scheme，供你自家软件稳定调用 |
| `VIEW` + http/https | 不做 | 会抢占浏览器与播放器，风险高，不值得 |

### 4.2 处理流程

```
Intent 到达
  → 解析：scheme 链接 / 分享文本中的 URL / S.title 文件名
  → 校验：仅 http、https；单次上限 1 条；长度与域名黑名单复用服务端规则
  → 已登录：直接 POST /download 投递
  → 未登录：写入待处理队列（DataStore），登录成功后自动投递
  → 反馈：顶部提示「已加入下载队列」，可选跳转任务页
  → 去重：服务端返回 duplicate 时提示「任务已存在」
```

### 4.3 下载落点

| 方案 | 说明 | 建议 |
| --- | --- | --- |
| 交给 CatDock 服务器 | 复用现有 `/download` 与任务队列，手机端零下载逻辑 | **推荐** |
| 手机本地下载 | 需自建 HLS 解析、分片合并、并发、断点、前台服务、通知、MediaStore/SAF 存储 | 不做，与项目定位重复 |

### 4.4 请求头（Cookie / Referer / UA）策略

**结论：不强制调用方传入，采用三级降级。**

| 级别 | 场景 | 做法 |
| --- | --- | --- |
| L1 默认 | 链接自带签名、可直接取流（如 `v26-default.365yg.com/...` 这类 CDN m3u8） | 不传任何请求头，服务端用默认 UA 直接下载 |
| L2 可选 | 调用方愿意传 | 自有 scheme 支持 `referer`、`cookie`、`ua` 参数；同时兼容读取 intent extras `S.referer`、`S.cookie`、`S.ua`（1DM 风格，缺失不报错） |
| L3 兜底 | 投递后服务端返回 401/403 | App 弹「补充请求头」表单，用户手填 Referer / UA / Cookie 后重试；可按域名记住模板 |

配套约定：

- 服务端 `/download` 已支持 `referer`、`cookie`、`userAgent`，无需改造；
- 默认 UA 使用服务端配置（建议桌面 Chrome UA），避免移动 UA 被部分站点拒绝；
- Cookie 只在内存与请求中使用，**不写入日志、不落盘明文**；
- 从外部 Intent 收到的请求头仅在本次投递生效，不做持久化，防止被其他 App 注入长期凭据。

## 5. 风险与限制

### 5.1 写死包名的 intent 无法接管（最主要限制）

`intent://...#Intent;package=idm.internet.download.manager.plus;...` 中 `package` 会把解析范围限定到该包，第三方应用无法伪造他人包名，CatDock 收不到。可行做法：

- 让调用方去掉 `package=`（只留 scheme），系统会弹出 CatDock/1DM 选择；
- 或调用方改用 `catdock://` 自有 scheme；
- 或改为「分享」方式调用。

### 5.2 私有 extras 不公开

1DM 除 `S.title` 外的请求头、Cookie、分片选择等 extras 无公开文档，无法保证 100% 等价；CatDock 只能接收 URL 与文件名。

### 5.3 鉴权与防盗链

需要 Cookie / Referer / UA 的站点，1DM 靠内置浏览器自动带上；CatDock 无浏览器，只能由调用方传入或用户在 L3 兜底表单里手填，详见 §4.4。

### 5.4 加密与 DRM

- AES-128 加密 HLS：取决于密钥是否可公开获取，N_m3u8DL-RE 可处理；
- Widevine 等 DRM：不支持。

### 5.5 平台限制

- Android 12+ 需显式 `android:exported="true"`（现有 MainActivity 已是）；
- Android 13+ 通知需 `POST_NOTIFICATIONS`（若加完成通知）；
- 单实例与冷启动：需 `singleTask` + `onNewIntent` 处理，避免重复开页。

## 6. 已确认事项与待确认

### 6.1 已确认（2026-12-06）

| 项 | 结论 |
| --- | --- |
| 链接形态 | m3u8 |
| 下载落点 | CatDock 服务器 |
| 网页嗅探 | 不需要 |
| 请求头 | 不强制，采用 §4.4 三级降级；截图中的 CDN 链接自带签名，属 L1 |

截图证据：1DM+ 下载弹窗显示链接 `https://v26-default.365yg.com/...`，「下载/引用页面链接」为空，说明该源不依赖 Referer。

### 6.2 待确认

1. **调用方式**：你的软件是把链接「分享」给下载器，还是用 `intent://...package=idm...` 直接拉起 1DM？这决定 §5.1 的绕过方式，也决定验收脚本怎么写。
2. **入口命名**：保留 `idmdownload` / `1dmdownload` 兼容名，还是只用 `catdock://`？
3. **完成反馈**：是否需要下载完成通知（Android 13+ 需申请通知权限）？
4. **失败兜底**：L3 补充请求头表单是否本期就做，还是先只提示失败。

## 7. 改动清单（方案落地时）

| 文件 | 改动 |
| --- | --- |
| `AndroidManifest.xml` | MainActivity 增加 `SEND`/`SENDTO`/`VIEW(idmdownload,1dmdownload,catdock)` 过滤器；`launchMode=singleTask` |
| `MainActivity.kt` | `onCreate`/`onNewIntent` 提取链接，交给状态层 |
| 新增 `IntentLinkParser.kt` | 解析 scheme 链接、`#Intent;...;end`、分享文本中的 URL 与 `S.title`；可选读取 `referer` / `cookie` / `ua` |
| 新增 `PendingLinks.kt` | 未登录时的待投递队列（DataStore 持久化） |
| `AppRepository.kt` | 复用 `download()`；映射 duplicate / blocked / keyword 错误 |
| `TasksScreen` / 导航 | 投递成功提示与跳转 |
| 服务端 | 无需改动（`/download` 已支持 url/saveName/referer/cookie/userAgent/format） |

## 8. 验收项

- `adb shell am start -a android.intent.action.VIEW -d "idmdownload://https%3A%2F%2Fexample.com%2Fa.m3u8"` 能唤起 CatDock 并入库；
- 任意 App「分享文本（含 URL）」到 CatDock 能入库；
- 未登录时链接不丢失，登录后自动投递且只投递一次；
- 重复链接提示「任务已存在」，不产生重复任务；
- 非 http/https 链接（file、content、javascript）被拒绝；
- 投递 m3u8 后服务端任务正常开始，任务页可见进度；
- 播放、登录、任务列表、画中画等功能无回归。

## 9. 影迷 v2.6.5 实测分析

### 9.1 基本信息

| 项 | 值 |
| --- | --- |
| 包名 | `com.qingsong.yingmi` |
| 版本 | 2.6.5（versionCode 265） |
| targetSdk | 28 |
| 技术栈 | Chaquopy（内嵌 Python）+ WebView（`assets/js/lib/cat.js` 等） |
| 保护 | 360 加固（`assets/libjiagu_a64.so`，`assets/.jgapp`），`classes.dex` 已加密 |

### 9.2 静态分析结论

- `classes.dex` 中检索 `idm.internet.download`、`idmdownload`、`1dmdownload`、`android.intent.action.SEND`、`ACTION_VIEW` 均为 **0 命中**，说明 dex 被加固加密，无法静态确认它如何拉起 1DM。
- 应用自带下载相关文案（「即将开始下载文件」「该任务已经存在」），说明它自身也有下载能力，1DM 可能是可选外链。
- 因此**必须做一次运行时验证**，再确定接入方式。

### 9.3 运行时验证（决定方案的关键一步）

在装有 1DM+ 的设备上，于影迷点一次「下载」，观察：

| 现象 | 判定 | 结论 |
| --- | --- | --- |
| 直接弹出 1DM 的「下载文件」窗口，无选择框 | A：`package` 写死 | CatDock 无法接管，只能改影迷或仿冒包名 |
| 先弹系统「打开方式 / 分享」选择框 | B/C：未写死包名 | CatDock 注册后可直接被选中，无需改影迷 |
| 弹出分享面板（含 1DM、微信等） | C：走 `ACTION_SEND` | 同上，注册 `SEND` 即可 |

有 adb 时可精确确认：

```
adb logcat -c
# 在影迷里点一次下载
adb logcat -d | grep -iE "START u0|cmp=" | tail -5
```

看 `cmp=` 里的包名/Activity 即可知道目标是 1DM 还是系统选择器。

### 9.4 对方案的影响

- **B/C 情况**：CatDock 只需注册 `SEND` / `SENDTO` / `VIEW` 过滤器，装好即可出现在影迷的候选列表里，甚至可设为默认，**完全不用改影迷**。
- **A 情况**：仍回到前面两条路——改影迷调用（一行）或仿冒 `idm.internet.download.manager.plus` 包名（不推荐，代价见 §5.1 与前述评估）。

### 9.5 建议执行顺序

1. 先做 CatDock 接收端（三种入口 + 投递服务器 + 未登录排队），这部分与 A/B/C 无关，必做。
2. 同步做一次 §9.3 的运行时验证。
3. 若为 B/C，直接完成，不改影迷；若为 A，再决定改影迷还是放弃。

### 9.6 实测结论：属于 A 情况

用户实测：在影迷点「下载」**直接弹出 1DM「下载文件」窗口，没有系统选择框**，判定为 A —— 调用中写死了 1DM 包名（或显式 Component）。

由此，CatDock 本体注册任何 scheme 都不会被影迷命中。可选路线只剩三条：

| 路线 | 做法 | 成本 / 风险 |
| --- | --- | --- |
| A1 改影迷 | 有源码则改一行 `setPackage("com.catdock.app")` | 最干净；但影迷是第三方且 360 加固，无源码时不可行 |
| A2 桥接 APK（推荐） | 单独出一个极简 APK，`applicationId=idm.internet.download.manager.plus`，监听 1DM 的 intent，解析后转发 `catdock://download` 给 CatDock | 需卸载真实 1DM+；属包名仿冒，安全软件可能提示；CatDock 主包不受影响，桥可随时卸载 |
| A3 继续用 1DM+ | 不改任何东西 | 与本项目目标相反 |

#### A2 桥接 APK 设计

```
影迷 --(intent: package=idm..., scheme=idmdownload, S.title=名称)--> 桥接 APK
桥接解析 url / name
  → 首次：弹窗填写服务器地址 + AUTH_KEY + 用户名 + 密码（保存在桥接私有存储）
  → 登录换令牌 → POST /download 直接投递服务端
  → 全程不打开 CatDock 主界面
```

桥接需要注册（对齐 1DM 清单）：

- Activity 名 `idm.internet.download.manager.Downloader`（影迷若用显式 Component 也能命中）
- `VIEW` + `idmdownload` / `1dmdownload` + `DEFAULT` / `BROWSABLE`
- `SEND` / `SENDTO` + `*/*`（覆盖分享式调用）
- 解析：`intent.data`、`EXTRA_TEXT`、`S.title` / `title` extra
- 转发后自身无界面，失败时 Toast 提示

限制：

- 不能与真实 1DM+ 共存（同包名不同签名）；
- 影迷若校验 1DM 版本号/签名会失败（概率低）；
- 上架商店不可行，只能侧载。

#### 待验证

- 影迷是否还检查 1DM 的版本号或其它特征（桥接装上后点一次即可验证）；
- 影迷传 URL 的字段是 `intent.data` 还是某个自定义 extra（首次运行用 logcat 确认）。

## 10. 1DM 桥接 APK 使用说明

### 10.1 包的分工

| 包 | 版本 | 作用 |
| --- | --- | --- |
| `catdock-v1.4.2-release.apk` | 1.4.2 | CatDock 主包，用于播放、任务管理、新建下载任务；已移除 `catdock://` 接收 |
| `catdock-1dm-bridge-v1.4-release.apk` | 1.4 | 桥接包，包名冒充 1DM+，自行登录并投递，**不需要 CatDock 在前台或后台** |

### 10.2 安装顺序

1. 安装主包：`adb install -r --user 0 catdock-v1.4.2-release.apk`（仅日常使用需要，与桥接无依赖）。
2. 卸载真实 1DM+（同包名不能共存）：
   `adb uninstall --user 0 idm.internet.download.manager.plus`
3. 安装桥接：`adb install --user 0 catdock-1dm-bridge-v1.4-release.apk`
4. 桥接无桌面图标，装完即生效，不用打开。

### 10.3 首次配置

在影迷点「下载」→ 弹窗中展开「服务器设置」，填写：

| 字段 | 说明 |
| --- | --- |
| 服务器地址 | 形如 `http://192.168.1.2:5010/前缀`，与 CatDock 登录页一致；也可直接粘贴登录页地址（`.../login.html`、`user.html`、`admin.html`），会自动截断到前缀 |
| 访问密钥 | AUTH_KEY |
| 用户名 / 密码 | CatDock 下载账号 |
| 信任自签名证书 | 使用自签 HTTPS 时勾选 |

点「开始下载」后配置保存在桥接私有存储，之后只显示链接与文件名。

### 10.4 日常使用

1. 在影迷点「下载」。
2. 弹窗只显示链接与文件名（可改）。
3. 点「开始下载」→ 提示「已加入下载队列」，**不打开 CatDock**。
4. 令牌过期会自动用保存的账号重登；登录失败才重新展开设置并提示原因。

### 10.5 注意事项

- 桥接与真实 1DM+ 互斥：想装回 1DM+ 必须先卸载桥接。
- 登录信息只存在桥接私有目录，卸载即清除；换服务器/账号需在弹窗里改。
- 桥接不上架商店，仅侧载使用。
