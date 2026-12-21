# Mean · Android

[![Android](https://github.com/W-Boat/Mean-Android/actions/workflows/android.yml/badge.svg)](https://github.com/W-Boat/Mean-Android/actions/workflows/android.yml)

Mean 是一个可以离线使用的中文日程、阅读和写作客户端。界面使用 Kotlin 和 Jetpack Compose，原生绘制日尺、弹性底栏、黑白球与纸页。原型控件移植记录见 [组件索引](COMPONENTS.md)。

## 获取调试版

1. 登录 GitHub，打开 [Android Actions](https://github.com/W-Boat/Mean-Android/actions/workflows/android.yml)，选择最新的成功运行。
2. 从 Artifacts 取 `Mean-debug`，解压后将 APK 安装到 Android 8.0 或以上设备。构建任务单独产出 APK，模拟器任务另行报告设备测试结果。
3. 进入「我的 → 控件实验室」，八组控件均使用客户端的 Kotlin 实现。实验数据和正式文稿分开。

这是调试签名版本。不同云端构建的调试证书可能变化，无法保证覆盖安装。请先从编辑页导出重要文稿，卸载会删除应用私有数据。正式发布需配置持久签名与发布流程。

## 从哪开始

- 日池支持切换日期、查看周轴、长按时间尺、勾选和修改安排。左下胶囊可直接拖动切换空间，右下角加号打开快捷气泡。
- 收藏含全部文稿和已收藏筛选，支持搜索、阅读、改写与批量选择。编辑时可专注、调整段落、使用 Markdown 工具及通过系统文件选择器导出。正文和标题持久化，本次编辑的撤销记录、阅读批注不跨会话。
- 书桌用黑白球切换输入、输出。我的页面按日统计完成项和打开阅读页次数，提供浅色、深色、字号和减少动效。
- Agent 是本地交互演练。可体验长文、引用、步骤干预和结果转稿。新一轮取代当前练习。回答来自内置样例，不接入在线模型，离线试句不采集声音。实验室不会执行 HTML、外部授权或联网请求。

## 技术选择

| 领域 | 方案 |
| --- | --- |
| 运行环境 | 单 Activity，Kotlin 2.0.21，JDK 17，最低 API 26，目标 API 35 |
| 设计与交互 | Compose Foundation、Canvas、Animatable、语义树与系统返回。Material 3 负责通用基础设施 |
| 状态和存储 | ViewModel 暴露 Compose 状态，SQLiteOpenHelper 串行后台事务，未写入与已保存分开反馈 |
| 构建 | AGP 8.6.1、Gradle Wrapper 8.7。仅在 GitHub Actions 中编译、测试和归档 |

[工作流](.github/workflows/android.yml) 支持 main 推送、PR 和手动运行。JVM 测试与 Android Lint 使用 Ubuntu Runner，仪器测试使用 API 34 的 x86_64 模拟器。查看 `quality-reports` 和 `compose-ui-reports`。云端验证不能替代实际设备上系统手势、软键盘和 GPU 的体验检查。

## 字体与数据边界

中文标题和正文采用 [思源宋体简中](SourceHan-OFL.txt)，数字采用 [STIX Two Math](STIX-OFL.txt)。暖纸与薄荷色调叠在背景上。Android 12 及以上支持硬件加速时，底栏复用页面绘制内容，只模糊胶囊和加号下方的区域。较早系统使用半透明衬底。

收藏展示八篇可离线阅读的内置示例，筛选中可只看个人文稿。示例收藏状态保存在本机，编辑时创建独立副本。《暮色落在水上》使用原生矢量插画。其余封面来自 Unsplash，按 [Unsplash License](https://unsplash.com/license) 使用，来源为[湖畔](https://images.unsplash.com/photo-1470770841072-f978cf4d019e)、[丘陵](https://images.unsplash.com/photo-1470252649378-9c29740c9fa8)、[公路](https://images.unsplash.com/photo-1500530855697-b586d89ba3ee)、[海浪](https://images.unsplash.com/photo-1518837695005-2083093ee35b)和[山谷](https://images.unsplash.com/photo-1476514525535-07fb3b4ae5f1)。

本客户端不申请互联网、全盘文件读取、麦克风或日历权限。资料仅保存在应用私有空间，导出与选取文件由系统选择器处理。Web 端数据不会自动迁入。
