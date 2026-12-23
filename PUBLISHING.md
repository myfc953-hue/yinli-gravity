# 发布指引（给维护者）

这个文件夹是已经清理过的公开源码副本：不包含签名密钥、本机 SDK 配置、旧 APK 或参考图，并且补上了 README、许可证、Gradle Wrapper 和发布素材。可以直接作为新的 GitHub 仓库内容使用。

**不要把开发目录里的签名密钥、密码、`local.properties` 或旧 APK 放进公开仓库。**

## 1. 先确认内容

- 确认游戏的代码、关卡、画面、音频来自你自己的实现；没有直接复制其他游戏的代码、关卡、素材或声音。
- 不要上传其他游戏的参考图、截图、Logo、音乐或素材。
- `README.md`、`LICENSE` 和 `SOCIAL_POST.md` 里如有需要，可以替换署名、链接和文案。

这不是法律意见；如果你对是否构成改编、是否需要授权不确定，尤其准备收费或大规模传播时，建议咨询专业律师。

## 2. 创建 GitHub 仓库

建议使用独特一些的仓库名，例如 `yinli` 或 `yinli-gravity`，不要使用其他游戏的完整名称或 Logo。

创建一个空仓库，不要勾选自动添加 README、.gitignore 或 License，因为本文件夹已经包含这些文件。推荐仓库描述：

> 一个离线、开源的 Android 引力轨道小游戏：10 个冒险关卡、无尽模式、关卡编辑器。Kotlin + Jetpack Compose。

推荐 Topics：`android`、`kotlin`、`jetpack-compose`、`indie-game`、`physics`、`gravity`、`open-source`。

## 3. 推送源码

在电脑上打开这个文件夹；如果 Git 提示需要身份，先配置你自己的 Git 用户名和邮箱：

```bash
git init -b main
git add .
git commit -m "Initial open-source release: v2.2.1"
git remote add origin https://github.com/<你的用户名>/<仓库名>.git
git push -u origin main
```

也可以用 GitHub Desktop 或 GitHub 网页的“上传文件”功能。上传时保持目录结构，并确认没有把 `keystore/`、`*.jks`、`local.properties`、`dist/`、`*.apk` 或参考图带进去。本文件夹的 `.gitignore` 已经忽略这些路径，但网页上传不执行 Git 忽略规则，要自己检查。

## 4. 发布 APK

在仓库页面点击 **Releases → Draft a new release**：

- Tag：`v2.2.1`
- Title：`引力 2.2.1`
- 上传手机里的 `引力-2.2.1.apk`（`/sdcard/Download/DSH-Go/引力-2.2.1.apk`）
- 发布说明可以直接用本文件夹的 `CHANGELOG.md` 中 2.2.1 部分

发布后，README 中的 Releases 相对链接就会生效。

仓库 **Settings → Social preview** 可以上传 `docs/banner.png`，这样分享 GitHub 链接时会有预览图。

## 5. 补截图和社交媒体

目前仓库带有原创横幅 `docs/banner.png` 和 `docs/banner-square.png`，还没有放游戏内截图。建议自己用手机拍 2–3 张干净截图（首页、冒险选关、游戏中的参考轨道、编辑器），放进 `docs/screenshots/`，再在 README 里引用。不要使用带调试编号的截图，也不要用其他游戏的截图。

`SOCIAL_POST.md` 里有小红书、微博/朋友圈、英文 X 的现成文案。发布前：

1. 确认 `SOCIAL_POST.md` 里的链接指向当前仓库地址；
2. 确认 GitHub 仓库已公开；
3. 确认 Releases 里有 APK；
4. 配图使用本项目的横幅和游戏截图。

## 6. 以后继续更新

如果要继续在这个公开副本上开发，签名密钥放在仓库外，再用本机的 Gradle 属性提供：

```properties
# ~/.gradle/gradle.properties
yinli.releaseStoreFile=/absolute/path/to/release.jks
yinli.releaseStorePassword=...
yinli.releaseKeyAlias=...
yinli.releaseKeyPassword=...
```

没有这些属性时，release 构建不带签名。不要创建 `keystore/` 并提交。如果旧签名密钥曾经被公开或共享过，请换一把新密钥重新签名；否则别人可以用它签出伪造更新。
