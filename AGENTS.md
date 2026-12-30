# MOMOTV：给 AI 代理的说明

MOMOTV 是一款电视桌面应用，口号「电视，回到简单。」Kotlin + Jetpack Compose。作者：刘默KYOMOMO。在开源项目 Aerial 的基础上开发。目标用户是**不会用电脑命令的普通人**。

## 约定

- 最低安卓 5.0（minSdk 21）。Compose 停在 1.9、Media3 停在 1.8，更高版本要求安卓 6。
- 代码的包名（namespace）仍是 `app.orchard.tv`，方便从上游摘取修复；应用包名（applicationId）是 `io.github.kyomomoxia.momotv`。组件名要用 `ComponentName(context, X::class.java)`，不要手拼。
- 界面清爽优先：默认只显示下一步要做的事，其余收起来。动效沿用现有的玻璃和焦点效果（`ui/components`）。不要加入苹果、当贝等公司的图标或截图。
- 界面文字放 `res/values*/strings.xml`，五种语言都要有。
- 不停用、不卸载系统应用；小米上不改系统默认桌面（会导致不能待机，见 Aerial #848）。
- 安装步骤只能依赖电视本身，手机可选，不能要求电脑。
- 不要提交 `local/`（签名密钥）。
- 宣传文案自己写，不要沿用 Aerial 的说法。
- **每次发布新版本，同时更新 `README.md`**：介绍、使用方法和 `docs/images/` 里的效果图，要和新版本一致；没在真机上拍的图要注明是渲染的。
- 作者一律写「刘默KYOMOMO」。`LICENSE`（和它在 `assets/LICENSE.txt` 的副本，两份要一致）里 Aerial 的版权行是 MIT 许可要求保留的，不能删改。

## 目录

- `setup/`：一键设置。`LocalAdb` 是 ADB 协议，`SetupPlan` 是要执行的命令，都不依赖安卓，可直接单测。
- `guard/`：守住桌面的无障碍服务。改动前先补测试。
- `docs/ARCHITECTURE.md`：上游的代码结构说明。
- `docs/devices/`：各机型的限制。

## 验证

`./gradlew testStandardReleaseUnitTest assembleStandardRelease assembleGuardRelease`。没有在真机上试过的，要写明没试过。
