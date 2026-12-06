# 贡献指南

感谢你考虑为 SPlayer Android 做贡献。本项目是个人学习与研究性质的开源项目，欢迎 Issue 反馈、文档改进与代码提交。

## 环境准备

- JDK 17
- Android SDK Platform 35 / Build-Tools 35
- Android Studio Ladybug 或更高版本（或命令行 Gradle）

在 `local.properties` 中配置 `sdk.dir`（该文件已被 `.gitignore` 排除，不会入库）。

如需构建签名 Release 包，复制 `keystore.properties.example` 为 `keystore.properties` 并填入你自己的签名信息；该文件与 `.jks` 密钥均不会入库。

## 开发流程

1. Fork 仓库并创建自己的分支：`git checkout -b feature/xxx`
2. 修改代码，保持 Kotlin 官方代码风格（`kotlin.code.style=official`）
3. 跑通验证：

   ```bash
   ./gradlew :app:testDebugUnitTest
   ./gradlew :app:assembleDebug
   ```

4. 提交前自查：
   - 不要提交任何 Cookie、手机号、token、密钥或个人隐私数据
   - 不要提交 `keystore.properties`、`*.jks`、`local.properties`、`*.apk`
   - 新增的截图请放入 `docs/screenshots/`，并在文档中引用
   - 涉及 UI 改动时，在手机与 TV（可用 `adb shell setprop debug.splayer.force_tv 1` 强制 TV 模式）两种形态各验证一次

5. 提交 PR，说明改动动机、验证方式与影响范围。

## Issue 反馈

提 Issue 时请尽量附上：

- 设备型号、Android 版本、App 版本（或 commit）
- 复现步骤与期望行为
- logcat 关键片段（可在首页「异常日志」入口导出）
- 截图（如有）

## 行为准则

- 尊重原始项目 [SPlayer](https://github.com/SPlayer-Dev/SPlayer) 的 AGPL-3.0 许可与贡献者
- 讨论保持友善、就事论事
- 不提交任何可能侵犯第三方版权或违反服务条款的内容

## 许可

提交即表示你同意你的贡献以 AGPL-3.0-or-later 许可发布。
