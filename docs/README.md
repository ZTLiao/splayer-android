# 项目文档索引

本目录收录 SPlayer Android 的设计、开发与验证文档。

| 文档 | 用途 | 适合谁看 |
| --- | --- | --- |
| [../README.md](../README.md) | 项目主页：功能总览、快速开始、构建与配置、项目结构、已知限制 | 所有访客 |
| [BRAINSTORM.md](BRAINSTORM.md) | 项目初期的头脑风暴与实现蓝图（历史规划快照，部分方案后续已调整） | 想了解设计动机与取舍的人 |
| [SPLAYER_NEXT_GAP.md](SPLAYER_NEXT_GAP.md) | 与 SPlayer-Next 的功能差异及同步记录 | 想了解与参考项目差距的人 |
| [REGRESSION.md](REGRESSION.md) | 各阶段回归测试记录、Bug 排查过程、验证结论与发布包校验 | 想了解质量保障与问题历史的人 |
| [screenshots/](screenshots/) | 回归与演示截图（仅保留文档引用部分） | 需要视觉佐证时 |

## 文档约定

- `REGRESSION.md` 按时间顺序追加章节，**历史记录不改写**，即使其中描述的功能后来被移除（例如扫码登录）。当前功能状态以根目录 `README.md` 为准。
- 截图统一放在 `screenshots/`，并在引用处使用相对路径；未被任何文档引用的截图不入库。
- 涉及账号、Cookie、手机号等敏感信息一律脱敏，不写入文档或代码。

## 相关链接

- 参考项目：[SPlayer](https://github.com/SPlayer-Dev/SPlayer)、[SPlayer-Next](https://github.com/SPlayer-Dev/SPlayer-Next)
- 贡献指南：[../CONTRIBUTING.md](../CONTRIBUTING.md)
- 许可证：[../LICENSE](../LICENSE)（AGPL-3.0-or-later）
