<div align="center">
<img src="docs/brand/icon.png" width="96" alt="MOMOTV 图标">

# MOMOTV

**电视，回到简单。**

打开就是自己常看的，爸妈也能一眼找到。手机点几下，就能给电视装好。

安卓 5.0 及以上 · MIT 开源

作者：**刘默KYOMOMO**
</div>

<p align="center"><img src="docs/images/tokyo.jpg" width="100%" alt="MOMOTV 主屏幕，动态壁纸「日式小镇」"></p>

<p align="center"><b><a href="https://github.com/kyomomoxia/MOMOTV/releases/latest">下载安装包</a></b> · <a href="#用安卓手机装推荐">用手机装</a> · <a href="#安装">怎么安装</a> · <a href="#怎么用">怎么用</a> · <a href="#动态壁纸">动态壁纸</a></p>

> 软件还在早期阶段，没有在各品牌电视上逐台测过。装之前可以先看[机型计划](#机型计划)，遇到问题请[告诉我们](https://github.com/kyomomoxia/MOMOTV/issues/new?template=device.yml)。

## 它有什么

- **没有广告，没有推荐位。** 主屏幕上只有你自己的应用。
- **一眼看到要紧的。** 左边是问候语、大时间、日期和农历、当地天气。
- **动态壁纸。** 在线挑选，全屏试看，喜欢再设为壁纸；4K 电视自动用 4K 版。
- **手机助手。** 用安卓手机一键把 MOMOTV 装到电视，还能给电视装别的软件、换壁纸、排图标。
- **手机扫码传。** 照片和视频扫码就能传到电视当壁纸，手机用流量也行，不用和电视连同一个网络。
- **窗外什么天气，电视里就什么天气。** 下雨时水滴在屏幕上滑落，下雪时雪积在图标上方，晴天有阳光，夜里有星星。
- **像水一样的玻璃。** 选中哪个图标，玻璃就在它上方轻轻隆起，荡开一圈水波。
- **随应用变色。** 选中哪个应用，它就立到时钟旁边，整个画面换成它的颜色。
- **切换有手感。** 左右移动时图标转身、流光扫过、两边让开，也可以换成弹跳或简洁。
- **照顾家里人。** 长辈模式只留几个大图标，儿童模式可以限制时间。
- **在电视上升级。** 控制中心点一下「软件更新」，多条线路自动选快的。

| | |
|:---:|:---:|
| <img src="docs/images/rain.webp" alt="下雨时，水滴在屏幕上滑落"><br>下雨 | <img src="docs/images/snow.webp" alt="下雪时，雪积在玻璃上"><br>下雪 |
| <img src="docs/images/follow.jpg" alt="随应用变色"><br>随应用变色 | <img src="docs/images/car.jpg" alt="动态壁纸 红色跑车"><br>动态壁纸 · 红色跑车 |
| <img src="docs/images/library.jpg" alt="动态壁纸库"><br>动态壁纸库 | <img src="docs/images/settings.jpg" alt="设置页"><br>独立的设置页 |

<p align="center"><img src="docs/images/assistant.jpg" width="80%" alt="MOMO 手机助手：找电视、选操作、看进度"><br>手机助手：找到电视，点一下就装</p>

<p align="center"><img src="docs/images/phone.jpg" width="70%" alt="电视热点，手机扫两次码就能传照片和视频"><br>电视热点：手机不在同一个网络，也能扫码传</p>

<sub>画面由程序渲染，应用图标是示例，实际显示你电视上的应用。</sub>

## 安装

### 用安卓手机装（推荐）

1. 手机下载安装 **momotv-phone.apk**：[国内下载](https://cdn.jsdmirror.com/gh/kyomomoxia/MOMOTV@dist/momotv-phone.apk) · [GitHub 下载](https://github.com/kyomomoxia/MOMOTV/releases/latest/download/momotv-phone.apk)。
2. 在电视设置里打开 **ADB 调试**，手机和电视连同一个 Wi‑Fi。手机助手里有各品牌的打开方法。
3. 打开手机助手，选你的电视，点 **「一键安装 MOMOTV」**，看到电视询问时选 **「始终允许」→「允许」**。

下载、安装、设为主屏幕会自动完成，之后可以把 ADB 调试关掉。需要安卓 7.0 及以上的手机。

**用 iPhone：** 苹果不允许这样的软件直接安装，第一次请用下面的 U 盘方法。装好以后，iPhone 扫电视上的码就能换壁纸、传照片，也能给电视装软件。

### 用 U 盘装

1. 在 [Releases](https://github.com/kyomomoxia/MOMOTV/releases/latest) 下载安装包，拷到 U 盘，插到电视上安装。
   - 先试 `momotv-standard.apk`；电视拒绝安装时换 `momotv-guard.apk`。
2. 在电视设置里打开 **ADB 调试**。
   - 小米 / 红米：设置 → 关于 → 在「产品型号」上连按确认键 → 返回，设置 → 账号与安全 → ADB 调试。
   - 其他品牌见 [各品牌打开 ADB 的方法](docs/devices/adb-by-brand.md)。
3. 打开 MOMOTV，按 **「一键设为主屏幕（不用电脑）」**，电视询问时选 **「始终允许」→「允许」**。
4. 完成后可以把 ADB 调试关掉。

装过 0.1.0 测试版的要先卸载。0.3.0 起，直接在电视上升级就行。

**不想用了：** 在电视的应用管理里卸载 MOMOTV，按主页键就回到原来的桌面。

<details>
<summary>为什么不用电脑也能设置</summary>

第三方桌面需要的几项权限，安卓只允许 ADB 授予。MOMOTV 自带一个很小的 ADB 客户端，连接**电视自己**（`127.0.0.1:5555`），只给自己授权，经过你在电视上确认才会执行。全部命令见 [`SetupPlan.kt`](shared/src/app/orchard/tv/setup/SetupPlan.kt)，不停用、不卸载任何系统应用。

手机助手用的是同一套方法，只是从手机连过去。下载的安装包会先核对签名，不是 MOMOTV 发布的不会安装。

还不支持只有「无线调试 + 配对码」的电视。
</details>

## 怎么用

| 想做什么 | 怎么按 |
|---|---|
| 打开应用 | 左右选中，按确认键 |
| 移动、隐藏应用，放进文件夹 | 在应用上长按确认键 |
| 打开控制中心 | 在第一排按「上」，再按确认键 |
| 换动态壁纸 | 控制中心 → 动态壁纸库 |
| 改时钟、天气、图标、特效 | 控制中心 → 桌面设置 |
| 换天气动效 | 控制中心 → 桌面设置 → 时钟与天气 → 天气动效 |
| 改玻璃隆起 | 控制中心 → 桌面设置 → 主屏幕 → 玻璃隆起 |
| 用手机发照片和视频 | 控制中心 → 桌面设置 → 手机传图和视频，扫码 |
| 用手机给电视装软件 | 手机助手 → 选电视 → 给电视装别的软件；iPhone 扫码后点「给电视装软件」 |
| 升级 | 控制中心 → 软件更新 |
| 回到第一排 | 按返回键 |

天气动效默认跟随当地天气，每小时更新一次，也可以固定成下雨、下雪或晴天。天气的城市不对，用手机扫码后可以改。电视卡顿时，到 桌面设置 → 声音与流畅度，把「效果」改成「流畅」。

## 动态壁纸

控制中心 → **动态壁纸库**，按分类浏览，点开全屏试看，满意再「设为壁纸」。试看不占电视空间，设为壁纸的才会保存，随时可以删除。库里的新内容会自动出现，不用升级软件。

### 用自己的照片和视频

控制中心 → 桌面设置 → **手机传图和视频**，有两种连接方式：

- **同一个网络：** 手机和电视连着同一个 Wi‑Fi，扫一个码就行。
- **电视热点：** 手机用流量、连着别的 Wi‑Fi 都行。先扫第一个码连上电视的 Wi‑Fi，再扫第二个码。手机提示「此网络无法上网」时，选「继续使用」。

选好照片或视频就开始传，传完自动设为壁纸，存在电视里。文件从手机直接到电视，不经过互联网，也不经过我们。视频支持 MP4、MOV，建议 1080p 或 4K 横屏。

第一次用电视热点，电视会问要不要给「附近设备」或「位置」权限，只用来开热点。个别电视不让软件开热点，可以反过来：打开手机的个人热点，让电视连上，再选「同一个网络」。

**想把作品放进库里给大家用：** 看[投稿说明](wallpapers)。只收自己做的，或作者允许自由分发的。

## 机型计划

| 阶段 | 品牌 | 状态 |
|---|---|---|
| 1 | 小米 / 红米 | 开发中 |
| 2 | TCL、雷鸟 | 计划中 |
| 3 | 创维、酷开 | 计划中 |
| 4 | 海信、东芝 | 计划中 |
| 5 | 索尼 | 计划中 |

各机型的限制见 [docs/devices](docs/devices)，是 Aerial 用户实测的记录，里面的安装命令只适用于 Aerial。

开机广告由电视固件播放，任何桌面都去不掉。

## 编译

```bash
./gradlew testStandardReleaseUnitTest assembleStandardRelease :phone:assembleRelease   # JDK 17、Android SDK 36
```

每次推送到 `main`，GitHub Actions 会自动测试并生成安装包。推送 `v0.6.0-test1` 这样的标签会发布测试版，`v0.6.0` 发布正式版（需要先配置签名密钥）。

## 许可

[MIT](LICENSE)，© 2026 刘默KYOMOMO。MOMOTV 在开源项目 [Aerial](https://github.com/pengchujin/aerial-tv)（MIT）的基础上开发，其版权声明保留在 LICENSE 中。Inter 字体使用 [SIL OFL](FONT-LICENSE-OFL.txt)，系统图标用 [Material Symbols](https://github.com/google/material-design-icons)（Apache 2.0），城市表来自 [GeoNames](https://www.geonames.org)（CC BY 4.0），天气来自 [Open-Meteo](https://open-meteo.com)。

动态壁纸里，「枝头歌手」「粉云草原」「花间小溪」取自 [Big Buck Bunny](https://peach.blender.org)，© Blender Foundation，CC BY 3.0，有剪裁。效果图里的「红色跑车」用 Khronos 的 [Car Concept](https://github.com/KhronosGroup/glTF-Sample-Assets) 模型，「日式小镇」用 Glen Fox 的 [Littlest Tokyo](https://artstation.com/artwork/1AGwX) 模型渲染，均为 CC BY 4.0。每张壁纸的来源见 [index.json](wallpapers/index.json)。

MOMOTV 与 Apple、小米、TCL 等公司无关。航拍影片版权归 Apple，由 Apple 的服务器直接播放；每日图片来自必应。
