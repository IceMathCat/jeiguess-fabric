# JEIGuess Fabric 文档

这里是 JEIGuess Fabric 的文档入口，面向想使用、配置或深入了解这个模组的读者。先按任务找到对应页面，再开始读。

## 按任务找文档

| 任务 | 先读 | 什么时候读 |
| --- | --- | --- |
| 使用候选、快捷键和鼠标操作 | [操作与候选参考](reference/controls.md) | 第一次打开搜索框，或想确认某个按键做什么 |
| 改分页、拼音、自定义别名或查看数据文件 | [配置参考](reference/configuration.md) | 想调整默认值，或需要理解收藏和历史存在哪里 |
| 排查面板不出现、拼音失效或配置损坏 | [常见问题排查](how-to/troubleshoot.md) | 行为与预期不同，需要逐项定位 |
| 理解代码边界、数据流或准备扩展功能 | [架构说明](explanation/architecture.md) | 修改核心逻辑前想先知道各部分的职责与约束 |
| 了解 AI 做了什么、验证到什么程度 | [开发、验证与 AI 角色](explanation/development-and-verification.md) | 评估能否信任某个构建，或准备贡献 |

## Inventory

- [how-to/](how-to)：遇到实际异常时的定位步骤。
  - [常见问题排查](how-to/troubleshoot.md) — 按症状检查焦点、原生补全、索引、拼音与配置恢复。
- [reference/](reference)：可查表的行为与数据规则。
  - [操作与候选参考](reference/controls.md) — 候选类型与优先级、键鼠动作、浮层尺寸规则。
  - [配置参考](reference/configuration.md) — 配置字段、默认值、范围、收藏历史结构和损坏恢复。
- [explanation/](explanation)：项目内部如何工作，以及验证和 AI 参与范围。
  - [架构说明](explanation/architecture.md) — 模块职责、数据流、绘制与输入顺序、失败隔离。
  - [开发、验证与 AI 角色](explanation/development-and-verification.md) — AI 开发声明、测试证据、未覆盖项和贡献约定。
- [assets/](assets)：README 与文档使用的真实客户端截图，不是产品运行时资源。
