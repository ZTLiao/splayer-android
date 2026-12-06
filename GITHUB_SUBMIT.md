# GitHub 上传操作清单

仓库已完成本地整理与首次提交，按以下步骤即可推送到 GitHub。

## 当前状态

- 本地仓库：`C:/projects/splayer-android`
- 已完成 2 次提交：
  - `31c2ee0` — feat: initial release of SPlayer Android（131 个文件）
  - 第二次 — fix: include UI screen sources excluded by overly broad gitignore（补充 24 个屏幕源码）
- 共 155 个文件入库，其中 94 个 Kotlin 源文件
- 工作区干净（`git status` 无输出）
- 构建验证：31 个单元测试通过，`assembleDebug` 成功

## 步骤 1：在 GitHub 创建空仓库

1. 打开 https://github.com/new
2. Repository name 建议：`splayer-android`
3. Description 建议：`Native Android music player with Jetpack Compose, Media3 and musician-oriented visuals`
4. **不要**勾选 "Add a README file" / "Add a license" / "Add .gitignore"（本地已准备好，避免冲突）
5. 选择 Public（AGPL-3.0 要求开源）
6. 点击 Create repository

## 步骤 2：推送本地仓库

在 `C:/projects/splayer-android` 执行（把 `YOUR_USERNAME` 换成你的 GitHub 用户名）：

```bash
git remote add origin https://github.com/YOUR_USERNAME/splayer-android.git
git branch -M main
git push -u origin main
```

如果 GitHub 要求登录，推荐使用 Personal Access Token 作为密码，或配置 GitHub CLI / SSH key。

## 步骤 3：推送后在 GitHub 页面完善

1. **About**：添加描述与 topics，建议标签：
   `android` `kotlin` `jetpack-compose` `music-player` `media3` `exoplayer` `android-tv` `agpl-3.0`
2. **README**：确认首页正常渲染图片与文档链接（已使用相对路径）
3. **Settings → Features**：按需开启 Issues、Discussions
4. **Settings → General → Default branch**：确认为 `main`
5. 可选：创建首个 Release，上传 `dist/SPlayer-Android-1.0.0-release.apk`（该文件被 gitignore，不会自动入库）

## 上传前已完成的规范检查

| 检查项 | 状态 |
| --- | --- |
| 敏感信息脱敏（手机号、账号昵称、Cookie、token） | ✅ |
| 签名凭据与密钥不入库（keystore.properties / *.jks） | ✅ gitignore |
| 测试手机号与真实账号资料从文档移除 | ✅ |
| 含真实账号资料的截图移除 | ✅ |
| 未引用的临时截图清理（140 张，约 100MB） | ✅ |
| 旧 APK / debug 包清理 | ✅ |
| LICENSE 完整 AGPL-3.0 文本 | ✅ |
| CONTRIBUTING.md 贡献指南 | ✅ |
| 文档交叉链接有效性（0 断链） | ✅ |
| README 过时功能描述修正 | ✅ |
| .gitignore 不误伤源码目录 | ✅ 已修复 screens/ → /screens/ |
| 单元测试 31 例通过 | ✅ |
| Debug 构建成功 | ✅ |
| 工作区干净 | ✅ |

## 注意事项

- **签名密钥**：`keystore.properties` 与 `keystore/splayer-release.jks` 已被 gitignore 排除，**务必自行备份**。丢失后无法用同一签名更新已安装用户。模板见 `keystore.properties.example`。
- **提交历史**：`REGRESSION.md` 是历史记录，其中保留了当时开发过程中的 Bug 描述（如扫码登录），即使这些功能后来被移除也不改写；当前功能状态以 `README.md` 为准。
- **自动构建**：如需 CI，可添加 GitHub Actions workflow（`.github/workflows/android.yml`），但需注意签名凭据应通过 Secrets 注入。
