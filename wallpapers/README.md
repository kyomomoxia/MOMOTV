# 动态壁纸库

电视上「个性化 → 动态壁纸库」显示的内容，全部从这个文件夹在线读取，不放进安装包。改动推送到 `main` 后，电视最迟半小时看到。

## 什么能放

- **自己做的**（程序渲染、自己画的、自己用 AI 生成且平台允许公开分发的），或
- **许可允许重新分发的**：CC0、公有领域、CC BY（要写 `--credit` 署名）。

不能放：抖音等平台上下载的视频；现成动漫、游戏、电影的角色和画面；带真实车标的宣传片；Pexels、Pixabay 的原片（它们的许可不允许这样分发）；露骨或暴力的内容。没有内容的分类不会显示在电视上。

用 AI 生成的提示词和设置见 [PROMPTS.md](PROMPTS.md)。

## 怎么加

```bash
tools/wallpaper.py add 文件.mp4 --id my-cat --category pets --zh 窗边小猫 --en "Cat by the Window" \
  --source "刘默KYOMOMO 用某某 AI 生成" --license "自有"
tools/wallpaper.py check
```

工具会转成老电视也能播的 1080p H.264、去掉声音、生成封面、算好校验值。不能首尾相接的镜头加 `--loop-fade 1.5`（首尾渐变）或 `--there-and-back`（放完倒着放回来，适合风景）。宽银幕影片用 `--crop-x` 选保留哪一段，0 是最左，1 是最右。原片是 4K 的，会另外生成一份 4K 版，只有 4K 电视会下载它。

国内加速线路 jsDelivr 有两条限制：单个文件不超过 20 MB，一个分支总共不超过 50 MB。主分支放不下以后，新壁纸加 `--ref wall-1`，视频和封面推到 `wall-1` 分支的 `wallpapers/` 里，主分支只更新 `index.json`；满了再开 `wall-2`。

构图：左上角是时间，下方约三分之一是 App 图标，主体放在**右侧偏上**最好。

`tools/wallpapers/` 是原创壁纸的渲染程序。
