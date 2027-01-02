![Northstar · Android 虚拟定位与路线模拟](docs/media/banner.png)

[**下载 APK**](https://github.com/Kcorena/Northstar/releases/latest) · [English](README.en.md) · [从源码构建](#从源码构建) · [反馈问题](https://github.com/Kcorena/Northstar/issues)

[![Latest release](https://img.shields.io/github/v/release/Kcorena/Northstar?label=APK&color=08785F)](https://github.com/Kcorena/Northstar/releases/latest) ![Android 9+](https://img.shields.io/badge/Android-9%2B-17564B) ![ARM64](https://img.shields.io/badge/ABI-arm64--v8a-17564B) ![Root optional](https://img.shields.io/badge/Root-optional-164655)

**Northstar** 是一款带悬浮摇杆的 Android 虚拟定位应用。在地图上选个地点，就能把手机的位置设在那里。开始移动后，拨一下摇杆外圈，松手就能沿这个方向一直走。也可以提前画好路线，切到其他应用后让它按路线走。

**支持 Android 9 及以上的 ARM64 手机，Root 可选。** 首次打开时，Northstar 会根据手机上的定位授权和可用工具推荐一种模式。

<table>
  <tr>
    <th width="33%">摇杆按压与回弹</th>
    <th width="33%">搜索地点并传送</th>
    <th width="33%">多点路线</th>
  </tr>
  <tr>
    <td align="center"><a href="docs/media/joystick.gif"><img src="docs/media/joystick.gif" width="280" alt="拉动中心、拨动外圈，再拖动六点手柄挪开摇杆"></a></td>
    <td align="center"><a href="docs/media/teleport.gif"><img src="docs/media/teleport.gif" width="280" alt="搜索达令港，确认传送，停止虚拟定位后回到蓝点"></a></td>
    <td align="center"><a href="docs/media/multistop.gif"><img src="docs/media/multistop.gif" width="280" alt="沿达令港点选途经点，撤销一次并重新选点"></a></td>
  </tr>
  <tr>
    <th width="33%">往返与重走</th>
    <th width="33%">收藏与查看</th>
    <th width="33%">滑动调速</th>
  </tr>
  <tr>
    <td align="center"><a href="docs/media/repeat.gif"><img src="docs/media/repeat.gif" width="280" alt="选择往返、调整趟数、对比重走后应用往返四趟"></a></td>
    <td align="center"><a href="docs/media/favorites.gif"><img src="docs/media/favorites.gif" width="280" alt="点星标保存地点，从收藏列表重新在地图上查看"></a></td>
    <td align="center"><a href="docs/media/speed.gif"><img src="docs/media/speed.gif" width="280" alt="拖动速度条，查看速度数值和滑块反馈"></a></td>
  </tr>
</table>

点击动图可单独查看。以上为 0.3.18 界面在本地生成的演示，使用悉尼示例地点、静态底图和预设搜索结果，省略了等待定位的时间。

**静态截图**　[悬浮摇杆](docs/media/map.png) · [选中地点](docs/media/pin.png) · [手机位置](docs/media/device.png) · [路线预览](docs/media/route.png) · [我的收藏](docs/media/library.png) · [循环设置](docs/media/repeat.png) · [设置](docs/media/settings.png) · [地图来源](#安装与数据)

## 开始使用

从 [Releases](https://github.com/Kcorena/Northstar/releases/latest) 下载并安装 APK。首次打开时可以直接设置定位，也可以点「稍后设置」先看地图。之后点地图右上角的齿轮，打开「设置 → 定位模式」即可重新检测。

- **免 Root**（新安装默认）　点「打开开发者选项」。支持的系统会滚动到「选择模拟位置信息应用」并高亮这一行。点开后选择 **Northstar**，再返回查看授权状态。没有高亮时，往下找「位置」分组。若未开启[开发者选项](https://developer.android.com/studio/debug/dev-options?hl=zh-cn)，可在「关于手机」里连点 7 次版本号。部分应用可能忽略模拟位置。
- **Root 模式**　适合已 Root 的手机。如果还没在开发者选项中选中 Northstar，且手机上能找到可执行的 `su`，应用会推荐此模式。检测时不会运行 `su` 或请求授权。要使用独立定位服务，请手动选中 Root 模式并在启动定位时授权。

切换前请先停止虚拟定位。选好模式后，回到地图点「启动虚拟定位」，允许使用手机位置。新会话从手机所在处开始，初始为暂停。手动停止后，再打开应用仍会保持关闭。要在其他应用里使用摇杆，还需允许「在其他应用上层显示」。

**设置**　点搜索栏右侧的齿轮，可以切换语言、查看悬浮窗权限、进入系统应用信息页，或查看版本记录和 GitHub 项目。

在「语言」里选择「跟随系统」「简体中文」或「English」。默认按系统语言列表的顺序匹配中文或英文，都不匹配时用英文。搜索会优先请求所选语言的地址，地图地名由底图提供。

| 想做什么 | 操作 |
| --- | --- |
| 固定在某个地点 | 点地图、搜索地址或输入 `纬度, 经度`，点「传送到此处」并确认。只落针不会改变位置。 |
| 自己控制方向 | 拨动摇杆外圈，白箭头指向前进方向。点中心开始移动，再点暂停。在主界面调速，范围为 0.5–5.0 m/s，每档 0.5 m/s。 |
| 走到指定地点 | 选好终点，点「两点直达」，从当前虚拟位置直线前往。 |
| 经过多个地点 | 选第一个途经点，点「多点规划」，继续点地图或搜索加点。选错可以撤销，选好后点「开始」。 |
| 重新选用手机位置 | 点右侧的绿色回转箭头，确认「归位并居中」。当前移动和路线会结束，虚拟点跟随新获取的手机位置，地图平滑移回该处。 |
| 停止虚拟定位 | 点 **「停止虚拟定位」**，地图会平滑返回手机位置。右侧的蓝色箭头表示虚拟定位已关闭。点底部「真实位置」可刷新位置并居中。 |

> 虚拟定位可能影响手机上的其他应用。暂停会保持当前虚拟坐标，收起摇杆只会隐藏控件。

### 悬浮摇杆

拖动工具栏右侧的六个点可以挪动摇杆。点斜向双箭头，用 **−** 和 **+** 在 80% 到 160% 之间调整大小，每次 10%。点回转箭头恢复 100%，点 **✓** 返回。大小会自动保存。

主界面的速度条可以收起。点底部状态栏或向下滑动即可收起，再点一次或向上滑动展开。

### 路线与循环

路线按选点顺序直线连接。想沿着街道走，可以在拐弯处加点，或导入一条现成的 GPX 轨迹。

开始走路线后，点底部路线卡片的「循环设置」。**从一端走到另一端算一趟**，当前这趟也算在内。总趟数可设为 1–999，行走或暂停时都能改，不会丢失当前进度。

也可以在出发前打开「我的收藏 → 路线」，点路线右侧的箭头，再点「编辑」预设走法和趟数。大字号下，三个选项会按文字宽度调整。[查看 0.3.18 循环设置示例](docs/media/repeat.png)

| 走法 | 以 A → B → C 为例 |
| --- | --- |
| 单程（默认） | 走到 C 就停。 |
| 往返，3 趟 | A → B → C，再沿 C → B → A 返回，最后从 A 走到 C。 |
| 重走，3 趟 | 每次都从 A 经 B 走到 C。前两次到 C 后直接传回 A。 |

走路线时，暂停和继续都可以用摇杆中心控制。外圈会保持锁定，暂停时也一样。想改为手动转向，先点「结束路线」，或点摇杆上方的红色方块，再点红底白勾确认。点 × 或等待 8 秒可取消。

### 地图与收藏

- **选点与传送**　点地图会在原地落针。搜索和收藏地点会对准底部面板上方的地图中心。传送时，图钉收成圆点，地图放大到街道级别。即使原位置在屏幕外也一样。已经放得很近时，镜头稍微拉远再回到你选的比例。
- **找回位置**　地图右侧的图钉和准星分别回到选点和当前虚拟位置，只移动地图视野。
- **保存地点和路线**　点星标保存，点搜索框旁的书签打开收藏。展开右侧箭头，能为地点重命名，或编辑路线名称、走法和趟数。
- **预览路线**　点收藏路线查看单程距离、点数和走法，当前路线会继续。拖动地图后，点准星可看全程。「返回收藏」保留列表位置，× 返回原地图。点「开始路线」并确认「传送并开始」后才切换。

### 导入与导出

四种格式都可以导入和导出。换机或备份时选 **Northstar 备份**，这样能保留地点、路线和循环设置。与其他应用交换时，可选 **GPX 路线、GPX 轨迹或 KML**，只保留名称和坐标。

导入前可预览数量。重复项会跳过，多段 GPX 轨迹会分段保存。导出文件包含明文坐标，分享前请检查内容。

## 安装与数据

- 软件包名为 `com.kcorena.gpsjoystick`。公开版有独立签名。若已有同包名的本地测试版，请先导出收藏，签名不同的 APK 无法直接覆盖。
- 打开地图需要网络。地图由 [MapLibre](https://maplibre.org/) 渲染，使用 [OpenFreeMap](https://openfreemap.org/) 的 Positron 底图，地图数据 © [OpenStreetMap contributors](https://www.openstreetmap.org/copyright)。输入时先匹配收藏，停顿 220 毫秒后通过 Android 系统地址服务查找建议。该服务可能联网，结果取决于设备。按键盘搜索键会向 [Nominatim](https://nominatim.openstreetmap.org/) 查询地址。坐标输入在本机解析。
- 只有 Root 模式会请求 Root 权限。两种模式都需要悬浮窗权限才能在应用外显示摇杆。以手机位置为起点时需要前台位置权限，允许精确位置后还可以接收卫星读数。起点会成为本机保存的虚拟坐标。查看该区域时会请求相应的地图瓦片。
- 归位时，Northstar 短暂释放系统定位源来获取新坐标，其他应用可能读到手机位置。若获取失败，虚拟点保留在原处，移动保持暂停。
- 停止时，免 Root 模式会移除自己注册的 GPS 和网络模拟定位源。若中途取消了授权，请在开发者选项中重新选中 Northstar，再点「重试停止」。Root 模式还会检查系统定位源状态。其他应用可能仍显示旧位置。若手机反复返回上次的虚拟坐标，地图会提示等待。蓝点表示手机返回的新读数，无法保证其他应用也已更新。

## 后续计划

优先解决长路线的编辑和复用。下面几项还在规划中。

- **路线编辑**　拖动途经点、调整顺序、撤销上一步，出发前预览总距离和预计用时。
- **定位诊断**　在界面上显示最近一次成功更新的时间，以及 Root 授权和定位服务状态。

## 源码导航

| 目录 | 内容 |
| --- | --- |
| [android-app](android-app/src/main/java/com/kcorena/gpsjoystick) | 地图、摇杆、路线引擎和定位服务 |
| [测试](android-app/src/test/java/com/kcorena/gpsjoystick) | 路线推进、备份读写和定位协议 |
| [gradle](gradle/wrapper) | 构建工具版本和启动文件 |
| [scripts](scripts) | APK 签名和发布脚本 |
| [docs](docs/releases) | 各版本的改动记录 |

[在浏览器里体验摇杆和速度条的八版交互原型](https://kcorena.github.io/Northstar-Motion/)。

## 从源码构建

使用 JDK 21 和 Android SDK 37。配置 `ANDROID_HOME`，或在本地 `local.properties` 中指定 `sdk.dir`。

```sh
./gradlew :android-app:testDebugUnitTest :android-app:assembleDebug
```

Windows 下使用 `.\gradlew.bat`。调试包位于 `android-app/build/outputs/apk/debug/android-app-debug.apk`。发布签名不随源码分发。

[版本记录](https://github.com/Kcorena/Northstar/releases) · [反馈问题](https://github.com/Kcorena/Northstar/issues)
