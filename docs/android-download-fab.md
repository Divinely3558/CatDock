# 下载页改版：移除粘贴链接行 + 新建任务悬浮按钮

## 1. 背景

当前「下载」页顶部有两处冗余入口：

1. 导航栏右上角的 `+`（新建任务）
2. 导航栏下方整行「粘贴链接…」输入框 + 「下载」按钮（`QuickAddRow`）

`QuickAddRow` 只能填一条链接、不能设置文件名/格式/Referer/Cookie/UA，实际使用时仍要打开「新建下载任务」面板，属于重复入口；同时它常驻占掉一屏顶部空间，任务列表被压缩。

## 2. 目标

- 删除 `QuickAddRow`（输入框 + 「下载」按钮）整行。
- 把「新建下载任务」入口改为右下角悬浮按钮（FAB 风格，类似悬浮球），点击打开现有 `NewTaskSheet` 面板。
- 导航栏右上角 `+` 同步移除（入口迁移，不是新增第二个入口）。
- 剪贴板自动读取能力保留在新面板里，不丢失。

## 3. 交互与视觉规格

### 3.1 悬浮按钮

| 项 | 规格 |
| --- | --- |
| 形状 | 正圆（`CircleShape`，覆盖 Material 3 默认的 16dp 圆角方形） |
| 直径 | 56dp（图标 24dp，居中） |
| 背景色 | `p.primary`（主色）；图标 `Color.White` |
| 阴影 | 沿用 Material 3 默认（6dp） |
| 距右边缘 | `spec.screenPadding`（16dp） |
| 距容器底部 | 16dp（位于任务列表容器底部之上，即底部标签栏之上） |
| 层级 | 在任务列表之上、`CatToastHost` 之下；面板打开时由 Dialog 遮罩自然覆盖 |
| 长按 | 无 |
| 拖动 | 支持：按住可拖到页面内任意位置，边界限制为水平 `screenPadding`、垂直上下各 16dp；松开后停在原处，不记忆到下次启动 |
| 边缘吸附 | 松手时若距左/右边缘 ≤48dp，自动吸附到该侧并移出按钮，只在屏幕内留 **10dp** 一点边，用 220ms 补间动画过渡；位移小于 12dp 视为轻点，不触发吸附 |
| 隐藏后的操作 | 视觉上只露 10dp，但向屏幕内额外开放 **44dp×56dp** 的透明抓取区：在此区域拖动会先把按钮完整拉出再跟手；轻点/双击该区域或轻点露出的那一小截，也会完整弹出 |
| 无障碍 | `contentDescription = "新建下载任务"` |

位置示意（主设备 1216×2640，标签栏顶边 2444）：

```
┌───────────────────────────┐
│ 下载                 ●    │  导航栏（无 + 按钮）
├───────────────────────────┤
│                           │
│  任务列表 / 空状态          │
│                           │
│                   ╭───╮   │  FAB：右下角，距右 16dp
│                   │ + │   │  底边 = 容器底部 - 16dp
│                   ╰───╯   │
├───────────────────────────┤
│   任务     聊天     我的    │  底部标签栏
└───────────────────────────┘
```

### 3.2 空状态文案

`CatEmptyState.hint` 由「在上方粘贴链接即可新建下载任务」改为「点右下角按钮新建下载任务」。

### 3.3 剪贴板行为

不变：打开新建面板时若剪贴板里有 http(s) 链接，自动填入链接框并显示「已读取剪贴板链接」脚注（现有逻辑在 `NewTaskSheet` 内，不依赖 `QuickAddRow`）。

## 4. 代码改动点

### 4.1 `ui/tasks/TasksScreen.kt`

| 位置 | 改动 |
| --- | --- |
| 第 230–232 行 `CatNavBar.actions` | 删除 `CatNavAction(Icons.Filled.Add, …)`，导航栏只保留标题与健康点 |
| 第 234 行 | 删除 `QuickAddRow(onSubmit = …)` 调用 |
| 第 250 行 | 空状态 hint 文案改为新文案 |
| 约 405–456 行 | 删除整个 `QuickAddRow` 私有 Composable（含其 `url` 状态），顺带清理不再使用的 `BasicTextField` / `TextStyle` / `SolidColor` 等 import |
| 第 225 行 `Box` 内、`CatToastHost` 之前 | 新增悬浮按钮，`Modifier.align(Alignment.BottomEnd).padding(end = spec.screenPadding.dp, bottom = 16.dp)`，点击 `newTaskOpen = true` |
| `onSubmit` 相关 | `QuickAddRow` 删除后若 `onSubmit` 形参不再有调用方，保留 `NewTaskSheet` 的提交路径即可 |

### 4.2 组件选型

直接用 Material Design 3 标准组件 `androidx.compose.material3.FloatingActionButton`（中文名：悬浮操作按钮），不自绘：

```kotlin
FloatingActionButton(
    onClick = { newTaskOpen = true },
    modifier = Modifier
        .align(Alignment.BottomEnd)
        .padding(end = spec.screenPadding.dp, bottom = 16.dp),
    containerColor = p.primary,
    contentColor = Color.White,
) {
    Icon(Icons.Filled.Add, contentDescription = "新建下载任务")
}
```

- 尺寸、圆角、点击态、水波纹、阴影（默认 6dp）全部沿用 Material 3 规范；
- 只覆盖 `containerColor` / `contentColor` 以贴合本站主色，不改形状与尺寸。

### 4.3 不受影响

- `NewTaskSheet` 面板本身（高度 72%、高级选项常开、底部按钮不被裁切）保持现状。
- 主包底部标签栏、`MainScreen` 布局、`CatBottomSheet` 一律不动。

## 5. 风险与边界

| 场景 | 处理 |
| --- | --- |
| 任务很长、列表滚动 | FAB 挂在 `TasksScreen` 根部 `Box`，不随列表滚动 |
| 加载骨架屏 / 空状态 | FAB 同样显示，保证任何状态都有入口 |
| 面板打开 | FAB 被 Dialog 遮罩覆盖，不需要动画隐藏 |
| Toast 提示 | FAB 在 `CatToastHost` 之下，Toast 不被遮挡 |
| 底部标签栏（含手势条区域） | FAB 以任务容器底边为基准 +16dp，天然在标签栏之上，不需要读导航栏 inset |
| 平板（1800×2880） | 同上，按容器定位，比例自适应 |
| RTL | 用 `Alignment.BottomEnd` + `end` padding，不写死 left/right |
| 深色主题 | 主色底 + 白色图标，沿用现有 `p.primary` 对比度 |
| 面板下沿与屏幕底边之间的暗缝（部分机型窗口被系统栏内缩、露出窗口底色） | `CatBottomSheet` 的对话框窗口改为真正铺满屏幕：`FLAG_LAYOUT_IN_SCREEN` + `FLAG_LAYOUT_NO_LIMITS`，并把窗口背景设为透明 |

## 6. 验证清单

1. 三台设备（主设备 1216×2640 / 平板 1800×2880 / 副设备 1080×2400）：FAB 完整在屏内，不与标签栏、手势条重叠。
2. 点击 FAB → 打开「新建下载任务」面板；面板底部「开始下载」完整可见。
3. 空列表与长列表两种状态下 FAB 位置一致。
4. 剪贴板内有链接时，打开面板自动填入并提示「已读取剪贴板链接」。
5. 导航栏不再有 `+`；页面顶部直接是任务列表（无输入行）。
6. 深色 / 浅色主题下 FAB 对比度正常；读屏播报「新建下载任务」。
7. 拖动：手指按住拖动可换位置，不会拖出页面；拖完后轻点仍能打开面板（不会误判为拖动）。

## 7. 预计改动范围

- `Android/app/src/main/java/com/catdock/app/ui/tasks/TasksScreen.kt`（删约 60 行，加约 12 行；`QuickAddRow` 及其专用 import 一并清理）
- 不涉及 `CatUi.kt`、服务端、桥接 APK、数据层
