# 3pFashion 0.10.0 安装与试用

在测试服用 `/fashion` 打开原版时装栏，左键底部绿宝石进入商城，右键查看收藏。试穿只需装好服务端和对应客户端。完成购买另需 [PlayerPoints](https://modrinth.com/plugin/playerpoints/version/Jgohk2ua)。

下文路径以发行版 `3pFashion-0.10.0.zip` 为准。源码包手动安装时，将 `examples/0.10.0/` 下的 `shop.yml` 和 `skin-library/` 放到 `plugins/3pFashion/`，NPC 示例按下文另行启用。

## 安装到空白测试服

1. 停服后把试用包里的 `server/plugins/` 合并到测试服的 `plugins/`。其中包括 `3pFashion.jar`、演示用 `shop.yml` 和三个自制模型。只拿 JAR 会生成空模型库。已有配置的服务器请比对后合并，避免覆盖原有价目和资源。
2. 客户端只选下表一行，把相应 `mods/` 里的 JAR 放到对应实例的 `mods/`。加载器、Fabric API、Paper 和 PlayerPoints 需要单独安装。不要把客户端 JAR 放到 Paper 上，也不要同时安装自带时装的融合客户端和独立版。
3. 启动 [Paper](https://papermc.io/downloads/paper)，用对应版本游戏连接。管理员执行 `/fashion info`，空服用演示包应有 3 个模型和已连接的时装客户端。箱子能打开、人物没有时装时，先看握手数和客户端版本。

| Paper 实测版本 | Java | 在客户端另装 | 试用包目录 |
| --- | --- | --- | --- |
| 1.12.2 #1620 | 8 | [Forge 14.23.5.2860](https://files.minecraftforge.net/net/minecraftforge/forge/index_1.12.2.html) | `client/1.12.2-Forge/` |
| 1.20.1 #196 | 17 | [Forge 47.4.32](https://files.minecraftforge.net/net/minecraftforge/forge/index_1.20.1.html) | `client/1.20.1-Forge/` |
| 26.4.1 #91，Beta | 25 | [Fabric Loader 0.20.1](https://fabricmc.net/use/installer/) 和 [Fabric API 0.170.1+26.4.1](https://modrinth.com/mod/fabric-api/version/PBs6hru1) | `client/26.4.1-Fabric/` |

三个版本共用一个服务端 JAR。按游戏版本安装对应的 0.10.0 客户端，三端均使用协议 3。请在匹配的游戏和服务器版本上测试。无需 Core3p、DragonCore、DragonArmourers、ILOCore 或 Citizens。

## 第一次试穿与购买

| 操作 | 预期结果 |
| --- | --- |
| 打开 `/fashion shop`，左键极光王冠 | 自动关闭面板，按 F5 查看。默认仅本人可见 30 秒。 |
| 执行 `/fashion cancel` 或等待到期 | 恢复当下穿搭。切换世界、死亡、离线或重载都会结束预览。 |
| 在已安装 PlayerPoints 的隔离服，用控制台给空白测试角色发 `points give 玩家名 250` | 商城右下显示余额 250。测试使用独立点券库，避免接入正式余额。 |
| 右键王冠，核对 100 点，点取消 | 回到商城，余额仍为 250。 |
| 再次右键，30 秒内左键确认 | 余额变为 150，永久解锁，进入收藏。反复点已拥有的时装不会二次扣点。 |
| 左键收藏穿戴，再打开 `/fashion` | 右键槽位隐藏或显示，左键将虚拟时装放回收藏。不会生成可取走的实物。 |
| 管理员执行 `/fashion give TideWings` 和 `/fashion give CometBlade` | 在时装栏 Shift + 左键背包中的物品，与王冠一起穿上。重启后检查三件外观、收藏和余额。 |

`/fashion try TideWings` 可直接试穿在售商品，`/fashion owned` 直接打开收藏。未装 PlayerPoints 时可免费试穿，无法购买。没有内置余额。以上三件演示商品按顺序为 100、120、80 点。高版本实机截图放在试用包的 `screenshots/` 下。

## 第一人称和接待员

- 在 1.20.1 或 26.4.1 切回第一人称，空手执行 `/fashion try CometBlade`，检查短剑和挥动效果。执行 `/fashion cancel` 后应恢复原状。在时装栏装入主手或副手时装再切换视角，确认左右手与游戏的惯用手设置一致。更换地图和使用望远镜时保留原版视图。
- 用 `right_arm`、`left_arm` 分组制作第一人称袖口。隐藏原手臂前先确保新袖口有可见几何。整件模型若只有 `root` 分组，高版本无法单独抽出袖口。使用嵌入式 PNG，动画使用数字关键帧。
- NPC 需要与服务端版本匹配的 [Citizens](https://wiki.citizensnpcs.co/Versions)。本次 1.20.1 使用 [2.0.32 b3200](https://ci.citizensnpcs.co/job/Citizens2/3200/)，26.4.1 使用 [2.0.45 b4287](https://ci.citizensnpcs.co/job/Citizens2/4287/)。基础时装栏和商城不依赖 Citizens。
- 将 `npc/TideKeeper.bbmodel` 放进模型库，将 `npc/npc.yml` 里的 `TideKeeper` 规则合并到插件 `npc.yml` 的 `names` 下。保留已有规则，确认 `config.yml` 的 `entities.enabled` 为 `true`。执行 `/fashion reload`，用 Citizens 的 `/npc create TideKeeper --type PLAYER` 创建人形 NPC。
- 从 6 格外走近到 4 格内，保持视线通畅，接待员会朝你招手。等动作结束后用主手右键，它会点头。退到 6 格以外，它会鞠躬。再次触发招手须离开并等待 20 秒冷却。朝向仅对该观察者显示。名字匹配会忽略空白和颜色，可在 `npcs` 下用数字 ID 单独覆盖。
- 模型自带 `animation.keeper.greet`、`animation.keeper.nod`、`animation.keeper.bow` 和 `animation.keeper.idle`。规则支持完整名称或末段简称，优先完整名称。高版本最多等 200 个客户端刻加载模型，完成后从头播放一次。动作结束回到基础姿态。切服、卸下模型或 NPC 消失会清理动作。

## 时装栏和商城

- `wardrobe.yml` 默认 10 个槽位，覆盖头饰、套装、上装、背饰、下装、鞋子、主手、副手及两个特效位。1 至 6 行，位置从 0 开始，最后一格用于取回已移除槽位的物品。调整位置时保留槽位 ID，副手使用 `off-hand`。底部有空位时才显示商城入口。
- 拿起一件实物后左键目标槽位可放入或替换。空光标左键取回，背包满会拒绝取回。收藏优先占用空位，可替换同类收藏，不会挤掉实物。时装栏仅改变外观。隐藏后，JW、护甲或手持来源的同类外观可能重新出现。
- `config.yml` 的 `library` 默认是 `plugins/3pFashion/skin-library/`，自定义位置建议用绝对路径。`models.yml` 可按文件名设置类别。`/fashion category 模型名` 检查分类，`/fashion inspect 玩家名` 检查来源，`/fashion view 玩家名` 只读查看。
- `shop.yml` 以 `skin` 精确关联不带后缀的文件名，`name` 用作展示。价格 `price` 是正整数点券。每页 28 件。`preview-seconds` 可填 1 到 600，`public-preview` 默认关闭。将单品 `enabled` 改为 `false` 即可下架。下架保留既有解锁，移除模型则暂时无法显示。模型名是永久收藏的标识，不要将已售名字改作另一件商品。
- 玩家权限 `3pfashion.use`、`3pfashion.shop`、`3pfashion.buy` 默认开放。单槽和单品均可追加 `permission`。单品权限约束上架浏览、试穿和购买，已解锁后穿戴检查槽位权限。管理权限为 `3pfashion.admin`，默认 OP。
- 用 `/fashion reload` 重载配置与模型。有效重载会关闭旧窗口。更新旧服时请合并 `lang.yml` 的商城消息。英文玩家界面可复制 `en/` 下的三个 YAML 到插件目录，按需合并已有槽位、价格和权限。
- 高版本在扣款前还会等待对应模型通过当前客户端的校验和解析。加载未完成请稍后重试。1.12.2 客户端只报告协议能力，应先确认每件商品的显示效果。

## 迁移旧时装

先在隔离环境使用有权使用及分发的资源副本。时装客户端会按需下载模型。请勿把不应发送给玩家的文件放进资源库。

1. 编辑 `plugins/3pFashion/migration.yml`。`directory` 默认指向 `../DragonArmourers`，相对于 3pFashion 数据目录。`models` 默认指向旧目录里的 `skin-library`。两项都可用绝对路径。只需旧模型、`skin.yml` 和可选的旧 `shop.yml`。无需复制旧授权或数据库配置。
2. 执行 `/fashion migrate check`。在 `plugins/3pFashion/legacy/report.txt` 核对同名同内容的复用、拟复制清单、冲突、缺失模型、Lore 与价格。预检只在 3pFashion 目录写报告。若已有主库，请确认报告使用的是正确的主库。
3. 执行 `/fashion migrate apply 方案号`，把最后一项换成预检给出的 16 位方案号。服务端重新计算方案，内容变化时需核对新报告。新模型按方案保存到 `legacy/方案号/models/`，原库不改动。主库已有同名不同内容的模型时保留主库，跳过冲突。
4. 旧 `skin.yml` 的 `item` 和 `entity` 列表用 `<->` 对应。装备优先读原有字符串 `skin`，1.12.2 和 1.20.1 位于物品 NBT，26.4.1 位于 `minecraft:custom_data`。没有标签时才尝试匹配去色、整理首尾空白后的整行 Lore。多条指向不同模型时跳过。界面的展示副本可以补图标，取回仍保留原物品。已有本服实体规则优先。
5. 旧 `shop.yml` 的 `Price` 和 `Unit` 供核对。默认不把旧单位视作点券。确认换算无误后才在新 `shop.yml` 设置 `import-prices-as-points: true` 并重载，手动配置的商品优先。用单品 `enabled: false` 屏蔽某条旧价格。
6. 用有标签、仅有 Lore、无关物品分别试穿、取回、重登核对。执行 `/fashion migrate off` 关闭导入层，保留归档及原库。关闭后仅来自归档的模型会停止显示。旧玩家购买史、容器库存及 `entityData` 内的逐实体或方块存档不会自动转入。

## 数据保护和核账

单服本地按 UUID 存档。升级前停服备份整个插件目录、玩家数据、外置模型库和 PlayerPoints 存储。保留 `wardrobe/`、`collections/`、`legacy/` 及全部 `.pending`。不要让多个服同时写同一份数据。跨游戏版本前在原版本取回所有实物，核对库存后用服务端正常升级流程迁移。不要把实物栏的二进制存档直接搬到不同版本。降级前还要先解除收藏穿戴并保留一致的旧版备份。

- `wardrobe/` 发生保护锁定时，停止该角色的操作，备份并对照玩家背包、原 `.dat`、候选 `.pending` 与日志。若无法确认交接状态，恢复同一时点的配套备份。不要直接删候选文件或重复补发。
- `collections/` 保存永久收藏和订单。确认购买时先落盘，再请求 PlayerPoints 扣款并核对余额。崩溃、余额变化不符或写入异常可能留下待核对订单。该玩家暂停新购买，不自动重扣。
- 管理员用 `/fashion orders 玩家名或UUID` 查看待核对订单与最近五次解锁，离线角色用 UUID。核实 PlayerPoints 流水、时间、金额、玩家和订单 UUID。证据不足时保留待核对状态。
- 仅控制台可在明确已扣时用 `fashion settle 玩家UUID 订单UUID paid` 记入收藏。明确未扣时用 `fashion settle 玩家UUID 订单UUID unpaid` 结束订单。两个操作都不会再扣点或退款。实物栏的保护锁无法用订单命令解除。

## 验证范围

本版实测 Paper 1.20.1 和 26.4.1 的三件商城样品、第一人称手持与袖口、Citizens PLAYER 动作、试穿取消、点券购买和收藏。1.12.2 验证服务端物品存取、重启恢复、配置迁移和测试点券，客户端完成编译和无界面模型及动作检查。本轮没有重开 1.12.2 游戏窗口验收画面。

支持 `.armour`、`.dragonarmourers` 和带内嵌贴图的 `.bbmodel`。高版本的箱子悬停预览为静态图。复杂权重、程序表达式、非人形实体、特殊挂点、深度自定义 GUI 和其他渲染模组需要逐项测试。26.4.1 所用 Paper 构建仍为 Beta。没有验证多服共享写入或大规模压力。请只使用有权分发给玩家的模型。
