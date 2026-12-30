<div align="center">
<img src="docs/brand/icon.png" width="96" alt="MOMOTV 图标">

# MOMOTV

**电视，回到简单。**

打开就是自己常看的，爸妈也能一眼找到。插上 U 盘，按几下遥控器就能装好。

安卓 5.0 及以上 · MIT 开源

作者：**刘默KYOMOMO**
</div>

> **开发中（0.2.0）。** 安装流程还没有在真电视上验证过，暂时不要装到家人每天用的电视上。

## 安装

1. 在 [Releases](https://github.com/kyomomoxia/MOMOTV/releases) 下载安装包，拷到 U 盘，插到电视上安装。
   - 先试 `momotv-standard.apk`；电视拒绝安装时换 `momotv-guard.apk`。
2. 在电视设置里打开 **ADB 调试**。
   - 小米 / 红米：设置 → 关于 → 在「产品型号」上连按确认键 → 返回，设置 → 账号与安全 → ADB 调试。
   - 其他品牌见 [各品牌打开 ADB 的方法](docs/devices/adb-by-brand.md)。
3. 打开 MOMOTV，按 **「一键设为主屏幕（不用电脑）」**，电视询问时选 **「始终允许」→「允许」**。
4. 完成后可以把 ADB 调试关掉。

### 它是怎么做到不用电脑的

第三方桌面需要的几项权限，安卓只允许 ADB 授予。MOMOTV 自带一个很小的 ADB 客户端，连接**电视自己**（`127.0.0.1:5555`），只给自己授权，经过你在电视上确认才会执行。全部命令见 [`SetupPlan.kt`](app/src/main/java/app/orchard/tv/setup/SetupPlan.kt)，不停用、不卸载任何系统应用。

还不支持只有「无线调试 + 配对码」的电视。

## 动态壁纸库

控制中心 → 个性化 → **动态壁纸库**。按分类在线浏览，点开全屏试看，满意再「设为壁纸」。试看不占电视空间，设为壁纸的才会下载保存，随时可以删除。素材要求和添加方法见 [wallpapers](wallpapers)。

### 还原

在电视的应用管理里卸载 MOMOTV，按主页键就回到原来的桌面。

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
./gradlew testStandardReleaseUnitTest assembleStandardRelease   # JDK 17、Android SDK 36
```

每次推送到 `main`，GitHub Actions 会自动测试并生成安装包。推送 `v0.2.0-test1` 这样的标签会发布测试版，`v0.2.0` 发布正式版（需要先配置签名密钥）。

## 许可

[MIT](LICENSE)，© 2026 刘默KYOMOMO。MOMOTV 在开源项目 [Aerial](https://github.com/pengchujin/aerial-tv)（MIT）的基础上开发，其版权声明保留在 LICENSE 中。Inter 字体使用 [SIL OFL](FONT-LICENSE-OFL.txt)，系统图标用 [Material Symbols](https://github.com/google/material-design-icons)（Apache 2.0），城市表来自 [GeoNames](https://www.geonames.org)（CC BY 4.0），天气来自 [Open-Meteo](https://open-meteo.com)。

MOMOTV 与 Apple、小米、TCL 等公司无关。航拍影片版权归 Apple，由 Apple 的服务器直接播放；每日图片来自必应。
