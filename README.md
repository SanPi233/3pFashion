# 3pFashion 0.10.0

给 Minecraft RPG 服的独立时装栏。玩家可以在原版箱子界面试穿、收藏和搭配时装。服主能给 Citizens 接待员绑定动作，也能从已有模型库导入外观。**服务端装插件，玩家装对应客户端模组。** 不要求 Core3p、龙核或 JW。

[安装与迁移](examples/0.10.0/README.zh-CN.md) · [English guide](examples/0.10.0/en/QUICKSTART.md) · [构建](BUILD.md) · [API](API.md) · [实测范围](TEST_RESULTS_0.10.0.md)

![TideKeeper 在 26.4.1 里招手、点头和鞠躬](evidence/0.10.0/TideKeeper.gif)

## 先试一件

1. 从 Releases 下载 `3pFashion-0.10.0.zip`。将 `server/plugins/` 的内容合并到空白 Paper 测试服。在客户端安装下表中匹配的加载器及模组。有旧配置先备份再合并。
2. 输入 `/fashion shop`，左键王冠后按 F5。也可以手上不拿东西，在高版本执行 `/fashion try CometBlade` 直接看短剑。用 `/fashion cancel` 恢复。
3. 第一次想用实物时，管理员执行 `/fashion give TideWings`。在 `/fashion` 中 Shift + 左键放入，右键切换显示，空光标左键取回。

| Paper | Java | 客户端 |
| --- | --- | --- |
| 1.12.2 #1620 | 8 | Forge 14.23.5.2860 |
| 1.20.1 #196 | 17 | Forge 47.4.32 |
| 26.4.1 #91 Beta | 25 | Fabric Loader 0.20.1 + Fabric API 0.170.1+26.4.1 |

| 试穿与点券 | 独立时装栏 | 第一人称 |
| --- | --- | --- |
| ![商城](evidence/0.10.0/shop.png) | ![时装栏](evidence/0.10.0/wardrobe.png) | ![空手试穿短剑](evidence/0.10.0/first-person.png) |

**商城** 默认仅本人预览 30 秒，不需要余额服务。安装 PlayerPoints 后，右键商品并确认可扣点解锁。已解锁的外观能从收藏反复穿戴，不生成可交易的副本。

**NPC** 在 `npc/` 里附带原创接待员。安装对应版本 Citizens，合并示例规则，创建名为 `TideKeeper` 的人形 NPC。靠近招手、右键点头、离开鞠躬。示例单独启用，不会更改现有 NPC 配置。

**迁移** 支持 `.armour`、`.dragonarmourers` 和含嵌入式 PNG 的 `.bbmodel`。先用 `/fashion migrate check` 核对旧模型、`skin.yml` 和价目。确认后才应用导入层，可通过 `/fashion migrate off` 关闭。旧玩家购买史、旧容器库存和实体个体存档不自动转入。模型会分发给客户端，请确认你有权使用及分发。

## English

3pFashion pairs a Paper plugin with a version-specific Forge or Fabric client mod. Install the matching client, open `/fashion shop`, and left-click an item for a private preview. PlayerPoints enables purchases. Citizens enables the optional animated greeter. Both integrations are optional. English menu files and the [setup guide](examples/0.10.0/en/QUICKSTART.md) are included.

## 许可与反馈

自有代码与原创示例使用 [GNU GPL v3 only](LICENSE)，另有 [Minecraft、加载器和插件 API 对接许可](EXCEPTION.md)。游戏、第三方依赖及服主另行提供的素材适用各自许可。本项目与 Mojang、Microsoft 及上述插件作者均无官方隶属关系。

反馈请提供服务端构建号、客户端加载器版本、操作步骤和预期效果。请遮去连接信息、玩家标识和私人数据，仅上传可以公开的最小复现模型。
