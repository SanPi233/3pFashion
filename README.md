# 3pFashion

换上新头盔，头上的王冠还在。3pFashion 给 Minecraft 玩家一个独立的时装栏，可以自由搭配头饰、翅膀和武器外观，换装备也能保留喜欢的造型。

**服务端安装 Paper 插件，玩家安装对应版本的 Forge 或 Fabric 模组。**

[下载 0.10.0 安装包](https://github.com/SanPi233/3pFashion/releases/download/v0.10.0/3pFashion-0.10.0.zip) · [中文安装指南](examples/0.10.0/README.zh-CN.md) · [English setup](examples/0.10.0/en/QUICKSTART.md) · [版本说明](https://github.com/SanPi233/3pFashion/releases/tag/v0.10.0)

| 商城试穿 | 时装栏 | 第一人称 |
| --- | --- | --- |
| ![左键试穿极光王冠](evidence/0.10.0/shop.png) | ![王冠、翅膀和短剑一起穿戴](evidence/0.10.0/wardrobe.png) | ![第一人称手持星轨短剑](evidence/0.10.0/first-person.png) |

## 试穿一套时装

安装包里有极光王冠、潮汐之翼和星轨短剑。装好后输入 `/fashion shop`，左键点王冠，按 F5 看效果。默认只有自己能看到，30 秒后恢复原来的搭配。想提前换回来就输入 `/fashion cancel`。

- **搭配**　输入 `/fashion` 打开时装栏。默认有 10 个位置，头饰、背饰和主副手都能单独更换。右键点格子可以暂时隐藏这一件。
- **收藏**　服主安装 PlayerPoints 后，玩家可以右键查看价格，确认后用点券解锁。输入 `/fashion owned` 就能从收藏里换上买过的时装。
- **第一人称**　在 1.20.1 和 26.4.1 上，空着手输入 `/fashion try CometBlade`，就能挥一挥图里的短剑。

## 选对客户端

三个版本共用一个 `3pFashion.jar`。玩家按自己的游戏版本选一行，安装相应的加载器和包里的客户端模组。

| Paper | Java | 玩家端 |
| --- | --- | --- |
| 1.12.2 | 8 | Forge 14.23.5.2860 |
| 1.20.1 | 17 | Forge 47.4.32 |
| 26.4.1（Beta） | 25 | Fabric Loader 0.20.1 + Fabric API 0.170.1+26.4.1 |

## 用自己的模型

支持 `.armour`、`.dragonarmourers` 和内嵌 PNG 贴图的 `.bbmodel`。已有龙之时装模型的服主可以先跑 `/fashion migrate check`，查看重名、缺失文件和 `skin.yml` 里的识别规则。[查看导入步骤](examples/0.10.0/README.zh-CN.md#从龙之时装导入模型)

## 给主城放个接待员

装好 Citizens，按[接待员示例](examples/0.10.0/README.zh-CN.md#让-npc-和玩家打招呼)创建 TideKeeper。走近时他会招手，右键点他会点头，走远了他还会鞠躬。

![TideKeeper 向玩家招手、点头和鞠躬](evidence/0.10.0/TideKeeper.gif)

## English

3pFashion gives players a wardrobe separate from their armor slots. Keep your crown on when you change helmets, try on wings, or swing a cosmetic sword in first person. Install the Paper plugin on the server and the matching Forge or Fabric mod on each player's client.

[Download 0.10.0](https://github.com/SanPi233/3pFashion/releases/download/v0.10.0/3pFashion-0.10.0.zip) and follow the [English setup guide](examples/0.10.0/en/QUICKSTART.md) to switch the menus to English. Open `/fashion shop` and left-click the Aurora Crown to try it on. Add PlayerPoints for purchases or Citizens for the animated greeter.

## 开发和反馈

[从源码构建](BUILD.md) · [插件 API](API.md) · [测试记录](TEST_RESULTS_0.10.0.md) · [反馈问题](https://github.com/SanPi233/3pFashion/issues)

反馈时请附上游戏版本、服务端构建号、客户端加载器版本和复现步骤。日志请隐去玩家信息和服务器地址。

项目代码和随包原创示例采用 [GPL-3.0-only](LICENSE)，另有 [Minecraft、加载器和插件 API 对接许可](EXCEPTION.md)。第三方软件和模型遵循各自的许可。本项目与 Mojang、Microsoft 及上述插件作者均无官方隶属关系。
