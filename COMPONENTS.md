# 原生控件索引

从「我的 → 控件实验室」打开。编号指 Web 原型的来源，多个状态可以共用一个原生组件。编号不等于独立 Kotlin 类的个数，也不表示每个交互都经过真机验证。代码位于 [dev.mean.app](app/src/main/java/dev/mean/app)。

| 家族 | 对照范围 | 维护入口 | 页面用法 |
|---|---|---|---|
| 基础与触感 | 001–004、搜索和滚动数字 | `Design.kt` | `MeanTheme`、`Glass`、`MeanCheck`、`MeanToggle`、`Segment`、`MeanButton`、`IconAction` 和 `SearchBox` 在各入口共享 |
| 导航与日尺 | 009–016、日尺和周轴 | `NavigationKit.kt` | `JellyDock` 接受点击与拖动，`QuickBubble` 从加号展开，`DayRuler` 长按提交到日期表单 |
| 浮层与反馈 | 017–024、037–039、065–072 | `FeedbackKit.kt` | 删除和失败复用 `ConfirmLayer`。实验室另含倒计时、等待、导入和断线模拟 |
| 阅读与纸片 | 041–050、057–058、062–064 | `ReaderKit.kt` | `ReadingPaper` 与 `NoteShelf` 读取宿主提供的文稿。示例图像使用插画 |
| 书写与输入 | 025–032、051–056、081–088 | `EditorKit.kt` | `WritingPad` 以文稿 ID 隔离编辑历史，`PromptComposer` 区分资料、引用、草稿与本轮队列 |
| 数字与品牌 | 034–035、073–080 | `IdentityKit.kt` | `InkOrb` 切换书桌，`HeatCalendar` 接到日池，`SleepingCat` 作为插画 |
| Agent 执行 | 089–104 | `RunKit.kt` | `AgentRun` 以本轮身份管理执行和中断，只有明确点击才把结果转成新文稿 |
| 交互卡片 | 105–120 | `CardKit.kt` | `ReadingChart` 用本机阅读次数。表单、练习、权限、恢复等使用隔离数据，114 改为本地排版预览 |

`NativeLab.kt` 只组织样例。`Day.kt`、`Desk.kt`、`MainActivity.kt` 组装真实页面。`Model.kt` 处理纯数据，`Store.kt` 处理 SQLite 和应用状态。大多数控件接受值与回调，页面负责确认和写入。

实际手势以 Android 系统返回和输入法优先。移动端底部避开系统导航条，宽屏将导航居中。降低动效可在「我的」开启。未迁移的内容包括真实媒体播放与转写、原型 121–132 的全部高级协作、完整网页资料迁移、在线 Agent 和云端同步。