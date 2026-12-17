# JEIGuess Fabric

让 JEI 的搜索框更懂你的中文习惯。这是一个面向 **Minecraft 1.20.1 / Fabric** 的客户端搜索助手：记不住物品的英文 ID？想快速打开常搜的模组？试试直接输入中文或拼音。

> [!IMPORTANT]
> **AI 开发声明：** 本项目的源码、测试和文档由 **AI 编程助手** 在项目所有者的需求、反馈与发布授权下开发、修订和整理。AI 生成的内容可能仍有错误，使用前请阅读[开发与验证说明](docs/explanation/development-and-verification.md)。

![JEIGuess Fabric 在 JEI 搜索框旁显示 zuanshi 的六条钻石物品建议；青色标题、黄色页码、紫色页签，第二条处于蓝色选中状态](docs/assets/overlay-zuanshi.png)

## 它能做什么

- **打开搜索框就有快捷入口**：空白搜索框旁显示收藏、最近使用、常搜和推荐模组。
 - **延续 JEIGuess 的界面语言**：近黑半透明面板、亮蓝描边、青色标题与彩色来源标签；输入时还可按来源切换页签。
- **中文、拼音、首字母都能找**：例如输入 `zuanshi` 或 `zs`，会给出 JEI 中真实存在的物品建议。
- **不只认识物品**：也能建议模组、物品标签，以及你在配置里写的自定义模组别名。
- **一键应用**：选中的建议可以直接填进 JEI 搜索框；中键收藏，右键复制。
- **只显示真正有用的内容**：候选浮层只画当前页实际存在的行，不再为不存在的行留一大块空白。
- **数据留在本机**：收藏和搜索历史只保存在游戏的 `config/jeiguess.json`，不联网。

## 安装

1. 准备一个 **Minecraft 1.20.1** 的 Fabric 实例。
2. 安装 [Fabric API](https://modrinth.com/mod/fabric-api)、[JEI 15.75.0.244 for Fabric 1.20.1](https://modrinth.com/mod/jei/versions?g=1.20.1&l=fabric) 和 JEI 的配置依赖 [MezzConfig](https://modrinth.com/mod/mezzconfig)。
3. 从 [Releases](https://github.com/IceMathCat/jeiguess-fabric/releases/latest) 下载本模组的 jar，放进实例的 `mods` 文件夹。
4. 启动游戏，进入存档后打开背包，点一下右下角的 JEI 搜索框。

最近一次真实验证使用的是 Fabric Loader 0.20.1。Loader 更旧时 JEI 可能会先拒绝加载。

## 怎么用

点击 JEI 搜索框后，模组的候选浮层会出现在搜索框附近。用 `↑` / `↓` 选一条，按 `Enter` 应用；也可以直接左键点它。

| 操作 | 效果 |
| --- | --- |
| 左键 | 把建议填进 JEI 搜索框并应用 |
| 中键 | 收藏或取消收藏这条建议对应的搜索词 |
| 右键 | 复制建议对应的实际搜索词 |
| `Tab` | 只填入搜索词，不立即退出编辑 |
| `PageUp` / `PageDown`、浮层上滚轮 | 候选较多时翻页 |

完整按键、鼠标行为和候选类型见[操作与候选参考](docs/reference/controls.md)。

## 配置

首次启动会生成游戏的 `config/jeiguess.json`。可以开关提示、调整每页行数和结果数、关闭拼音，或为译名不全的模组添加别名；改完重启游戏生效。字段、默认值和示例见[配置参考](docs/reference/configuration.md)。

## 文档

- [文档导航](docs/README.md)：按任务找到需要的那一页。
- [常见问题排查](docs/how-to/troubleshoot.md)
- [配置](docs/reference/configuration.md) · [操作与候选](docs/reference/controls.md)
- [架构说明](docs/explanation/architecture.md) · [开发、验证与 AI 角色](docs/explanation/development-and-verification.md)

## 项目说明

本项目是受 [Maixr/JEIGuess](https://github.com/Maixr/JEIGuess) 启发的独立 Fabric 实现，不是上游的完整移植，也不是 JEI 官方组件。候选浮层的配色、标题页签与帮助排版直接参照上游的 `SuggestOverlay`；搜索规则、候选引擎与 Fabric 输入接入是本项目自己的实现，且不修改 JEI 的搜索存储。

代码与文档采用 [MIT License](LICENSE)；拼音数据来源和上游致谢见 [NOTICE](NOTICE) 与 [第三方许可全文](THIRD_PARTY_NOTICES.md)。欢迎提交 Issue 和 Pull Request，开发约定见[开发与验证说明](docs/explanation/development-and-verification.md)。
