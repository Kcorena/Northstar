![Northstar · Android 虚拟定位与路线模拟](docs/media/banner.png)

[**下载 APK**](https://github.com/Kcorena/Northstar/releases/latest) · [English](README.en.md) · [从源码构建](#从源码构建) · [反馈问题](https://github.com/Kcorena/Northstar/issues)

[![Latest release](https://img.shields.io/github/v/release/Kcorena/Northstar?label=APK&color=08785F)](https://github.com/Kcorena/Northstar/releases/latest) ![Android 9+](https://img.shields.io/badge/Android-9%2B-17564B) ![ARM64](https://img.shields.io/badge/ABI-arm64--v8a-17564B) ![Root required](https://img.shields.io/badge/Root-required-164655)

**Northstar** 是一款 Android 虚拟定位工具。你可以在地图上画一条路线，切到待测应用观察位置变化。想临时换个方向，结束路线后直接拨动悬浮摇杆。下次回归测试，打开收藏就能重走同一条路线。

**需要 Root 和 64 位 ARM 设备。** 目前仅提供简体中文界面，主要在 Android 16 上测试。

| 摇杆转向与调速 | 收藏路线预览 | 地点管理 |
| :---: | :---: | :---: |
| [![拖动摇杆外圈转向，再调节速度](docs/media/joystick.gif)](docs/media/map.png) | [![达令港东岸七点路线，往返四趟](docs/media/route.png)](docs/media/route.png) | [![收藏页中的悉尼地标](docs/media/library.png)](docs/media/library.png) |

以上为本地模拟画面，使用悉尼示例数据和静态底图。[查看静态图](docs/media/map.png) · [地图来源](#安装与数据)

## 适合哪些测试

- **手动改变位置**　拨动外圈调整方向，点中心暂停或继续。速度从 0.5 到 5.0 m/s，每档相差 0.5 m/s。
- **重复走同一条路线**　选两个或多个点，按顺序直线连接。支持单程、往返和回到起点重走，最多 999 趟。
- **复用测试数据**　可导入和导出 GPX 路线、GPX 轨迹与 KML。要保留循环设置，请用 Northstar 备份。

## 第一次使用

<img src="docs/northstar.svg" alt="Northstar" width="68" align="right">

从 [Releases](https://github.com/Kcorena/Northstar/releases) 下载签名 APK。打开应用时，Northstar 会尝试在上次保存的位置启动虚拟定位，初始状态为暂停。请在专用测试设备上使用，定位变化可能影响其他应用。

1. 在地图上选点，或在搜索框输入地址、`纬度, 经度`。点「传送到此处」将位置移到起点。
2. 选择终点，点「两点直达」直线前往。要经过多个地点，点「多点规划」，轻点地图或搜索添加途经点，选错可以撤销，再点「开始」。路线按点的顺序连线，不会自动沿道路规划。
3. 启动定位时默认显示摇杆，初始为暂停。首次使用若未授权，点「开启摇杆」，允许在其他应用上层显示。外圈调整方向，松手后保持航向。点中心切换移动和暂停。速度在主界面调节，范围为 0.5–5.0 m/s，步长 0.5 m/s。
4. 轻点底部的状态栏或向下滑动，收起速度和操作按钮。再点一次或向上滑动即可展开。
5. 测试结束后点 **「停止虚拟定位」**，让系统恢复正常定位。暂停会继续保持虚拟坐标，关闭摇杆只会隐藏控件。

### 调整摇杆大小

点摇杆上方的斜向双箭头，用 **−** 和 **+** 在 80% 到 160% 之间调整，每次 10%。点回转箭头恢复 100%，点 **✓** 回到普通工具栏。大小会自动保存。要移动摇杆，拖动右侧的六个点。

转向时以白箭头为准，绿色弧线的拖尾只表示刚才的转动方向。可以在浏览器里[对比摇杆和速度条的八版原型](https://kcorena.github.io/Northstar-Motion/)。

拖动整盘时，刻度圈会轻轻晃动，当前朝向保持不变。速度条每档相差 0.5 m/s。拖过两端再松手，滑条会弹回，速度保持在对应的最低档（0.5 m/s）或最高档（5.0 m/s）。

### 路线循环

开始行走后，在底部路线卡片点「循环设置」。输入总趟数（1–999），也可以用减号和加号调整。**从一端走到另一端算一趟**，当前这趟也计入总数。

| 走法 | 从 A 经 B 到 C，设为 3 趟 |
| --- | --- |
| 单程（默认） | 只走 A → B → C 一次 |
| 往返 | A → B → C，再沿 C → B → A 返回，最后走 A → B → C |
| 重走 | 走三次 A → B → C。前两次到 C 后直接传回 A |

途中改设置会保留当前进度。暂停期间也能改。要在其他应用里提前结束，点摇杆上方的红色方块，再点红底白勾。点 × 或等待 8 秒取消。路线行走和暂停时，外圈方向锁定。

### 地图和收藏

直接点地图会原地落针。搜索结果和收藏地点会把地图带到所选位置。右侧图钉、准星分别找回上次选点和当前虚拟位置，只移动地图。要改变虚拟位置，点「传送到此处」。

点星标保存地点或路线。点搜索框旁的书签打开收藏，点名称在地图上查看。展开右侧箭头可以给地点「重命名」，或用「编辑」修改路线名称、走法和趟数。

路线预览会显示单程距离、点数和走法。拖动地图后，点准星可以重新看全程。「返回收藏」保留列表位置，点 × 回到原地图。预览期间，正在行走的路线会继续。点「开始路线」并确认「传送并开始」才会切换到收藏路线。

换机时用 **Northstar 备份**，它包含收藏和循环设置。与其他应用交换时可选 GPX 路线、GPX 轨迹或 KML，这三种格式只保留名称和坐标。导入时会预览数量、跳过重复项，GPX 的多段轨迹按段保存。导出文件包含明文坐标，请妥善保管。

## 安装与数据

- 软件包名为 `com.kcorena.gpsjoystick`。公开版有独立签名。若已有同包名的本地测试版，请先导出收藏，签名不同的 APK 无法直接覆盖。
- 打开地图需要网络。地图由 [MapLibre](https://maplibre.org/) 渲染，使用 [OpenFreeMap](https://openfreemap.org/) 的 Positron 底图，地图数据 © [OpenStreetMap contributors](https://www.openstreetmap.org/copyright)。输入时先匹配收藏，停顿 220 毫秒后通过 Android 系统地址服务查找建议。该服务可能联网，结果取决于设备。按键盘搜索键会向 [Nominatim](https://nominatim.openstreetmap.org/) 查询地址。坐标输入在本机解析。
- Root 用于启动定位进程，悬浮窗权限用于显示摇杆。自 0.3.10 起，应用不再申请 Android 的粗略或精确位置权限。

## 后续计划

优先解决长路线的编辑和复用。以下功能仍在规划中，顺序可能随测试结果调整。

- **路线编辑**　拖动途经点、调整顺序、撤销上一步，出发前预览总距离和预计用时。
- **定位诊断**　在界面上显示最近一次成功更新的时间，以及 Root 授权和定位服务状态。
- **英文界面**　从地图、摇杆和收藏页开始补齐英文文案。

## 源码导航

| 目录 | 内容 |
| --- | --- |
| [android-app](android-app/src/main/java/com/kcorena/gpsjoystick) | 地图、摇杆、路线引擎和定位服务 |
| [测试](android-app/src/test/java/com/kcorena/gpsjoystick) | 路线推进、备份读写和定位协议 |
| [gradle](gradle/wrapper) | 构建工具版本和启动文件 |
| [scripts](scripts) | APK 签名和发布脚本 |
| [docs](docs/releases) | 各版本的改动记录 |

## 从源码构建

使用 JDK 21 和 Android SDK 37。配置 `ANDROID_HOME`，或在本地 `local.properties` 中指定 `sdk.dir`。

```sh
./gradlew :android-app:testDebugUnitTest :android-app:assembleDebug
```

Windows 下使用 `.\gradlew.bat`。调试包位于 `android-app/build/outputs/apk/debug/android-app-debug.apk`。发布签名不随源码分发。

[版本记录](https://github.com/Kcorena/Northstar/releases) · [反馈问题](https://github.com/Kcorena/Northstar/issues)
