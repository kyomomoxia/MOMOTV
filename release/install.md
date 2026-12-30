## 下载哪个
- **momotv-phone.apk**：装在**安卓手机**上，用它一键给电视安装（[国内下载](https://cdn.jsdmirror.com/gh/kyomomoxia/MOMOTV@dist/momotv-phone.apk)）
- **momotv-standard.apk**：装在电视上，先试这个
- **momotv-guard.apk**：装在电视上，电视拒绝安装上面那个时再用

电视和盒子要安卓 5.0 及以上，手机要安卓 7.0 及以上。已经装过 0.3.0 或更新版本的，直接在电视上点 **控制中心 → 软件更新** 就行。

## 第一次安装
**有安卓手机：** 手机装上 momotv-phone.apk，按里面的提示打开电视的 ADB 调试，选电视，点「一键安装 MOMOTV」，电视询问时选「允许」。

**没有安卓手机：**
1. 装过 0.1.0 或 0.2.0 测试版的，先卸载（那两版用的是临时签名）。
2. 把安装包拷到 U 盘，插到电视上安装。
3. 在电视设置里打开 **ADB 调试**。小米 / 红米：设置 → 关于 → 在「产品型号」上连按确认键 → 返回，设置 → 账号与安全 → ADB 调试。其他品牌见[这份说明](https://github.com/kyomomoxia/MOMOTV/blob/main/docs/devices/adb-by-brand.md)。
4. 打开 MOMOTV，按「一键设为主屏幕（不用电脑）」，电视询问时选「允许」。

不想用了，在电视上卸载 MOMOTV，就会回到原来的桌面。遇到问题请到 [Issues](https://github.com/kyomomoxia/MOMOTV/issues/new?template=device.yml) 反馈，写上电视型号。

作者：刘默KYOMOMO
