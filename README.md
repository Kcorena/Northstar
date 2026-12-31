<img src="docs/northstar.svg" alt="" width="88" align="right">

# Northstar

**简体中文** · [English](README.en.md) · [下载 APK](https://github.com/Kcorena/Northstar/releases/latest)

Northstar 是一款用于 Android 真机测试的虚拟定位工具。你可以在地图上选点、按指定速度走完一条路线，也可以切换到待测应用，用悬浮摇杆随时调整方向。

**需要 Root 和 64 位 ARM 设备。** 主要测试环境为 Android 16。应用界面为简体中文。

## 第一次使用

从 [Releases](https://github.com/Kcorena/Northstar/releases) 下载签名 APK。打开应用时，Northstar 会尝试在上次保存的位置启动虚拟定位，初始状态为暂停。请在专用测试设备上使用，定位变化可能影响其他应用。

1. 在地图上选点，或在搜索框输入地址、`纬度, 经度`。点「传送到此处」将位置移到起点。
2. 选择终点，点「两点直达」直线前往。要经过多个地点，点「多点规划」，轻点地图或搜索添加途经点，选错可以撤销，再点「开始」。路线按点的顺序连线，不会自动沿道路规划。
3. 想手动控制时，点「开启摇杆」，按提示允许在其他应用上层显示。外圈调整方向，松手后保持航向。点中心切换移动和暂停。速度在主界面调节，范围为 0.5–5.0 m/s，步长 0.5 m/s。
4. 轻点底部的状态栏或向下滑动，收起速度和操作按钮。再点一次或向上滑动即可展开。
5. 测试结束后点 **「停止虚拟定位」**，让系统恢复正常定位。暂停会继续保持虚拟坐标，关闭摇杆只会隐藏控件。

摇杆上方的短栏有两个控件。拖动右侧六点手柄移动摇杆，点左侧箭头返回地图。地图右边的准星用于聚焦当前位置，回转箭头可在确认后还原到真实位置并重新启动虚拟定位。

行走时地图跟随当前位置，转动摇杆也会回到当前位置。渐隐扇形和箭头指示航向，地图始终朝北。点选或搜索地点时直接显示罗盘图钉，预览和规划期间可以自由看图。关闭预览后继续行走会恢复跟随，点准星可清除图钉。开启系统触感后，摇杆外圈仅在按下和松手时反馈，速度条保留换挡反馈。

点星标保存地点或路线。搜索框右侧的书签打开「我的收藏」。可按名称筛选，按名称或收藏顺序升降排列。轻点地点预览位置，路线菜单中可开始行走。右上角的向下箭头导入备份，向上箭头导出备份，重复项和历史记录会跳过。公开版接受 `.northstar_bak` 和兼容的明文收藏 JSON。导出的备份包含明文坐标，请妥善保管。

## 安装与数据

- 软件包名为 `com.kcorena.gpsjoystick`。公开版有独立签名。若已有同包名的本地测试版，请先导出收藏，签名不同的 APK 无法直接覆盖。
- 打开地图需要网络。地图由 [MapLibre](https://maplibre.org/) 渲染，使用 [OpenFreeMap](https://openfreemap.org/) 的 Positron 底图，地图数据 © [OpenStreetMap contributors](https://www.openstreetmap.org/copyright)。输入时先匹配收藏，停顿 220 毫秒后通过 Android 系统地址服务查找建议。该服务可能联网，结果取决于设备。按键盘搜索键会向 [Nominatim](https://nominatim.openstreetmap.org/) 查询地址。坐标输入在本机解析。
- 读取真实位置需要位置权限。Root 用于启动定位进程，悬浮窗权限仅用于显示摇杆。不同系统对定位服务的限制有所不同。

## 后续计划

优先解决长路线的编辑和复用。以下功能仍在规划中，顺序可能随测试结果调整。

- **路线编辑**　拖动途经点、调整顺序、撤销上一步，出发前预览总距离和预计用时。
- **GPX 导入与导出**　在电脑和手机之间交换测试路线。
- **定位诊断**　在界面上显示最近一次成功更新的时间，以及 Root 授权和定位服务状态。
- **英文界面**　从地图、摇杆和收藏页开始补齐英文文案。

## 从源码构建

使用 JDK 21 和 Android SDK 37。配置 `ANDROID_HOME`，或在本地 `local.properties` 中指定 `sdk.dir`。

```sh
./gradlew :android-app:testDebugUnitTest :android-app:assembleDebug
```

Windows 下使用 `.\gradlew.bat`。调试包位于 `android-app/build/outputs/apk/debug/android-app-debug.apk`。发布签名不随源码分发。

[版本记录](https://github.com/Kcorena/Northstar/releases) · [反馈问题](https://github.com/Kcorena/Northstar/issues)
