# 3pFashion 0.10.0 安装指南

[下载安装包](https://github.com/SanPi233/3pFashion/releases/download/v0.10.0/3pFashion-0.10.0.zip) · [English guide](en/QUICKSTART.md)

服务端装 Paper 插件，每位玩家装对应的客户端模组。装好后就能打开时装栏，免费试穿王冠、翅膀和短剑。

[自定义商城和槽位](#自定义商城和槽位) · [接待员示例](#让-npc-和玩家打招呼) · [导入旧模型](#从龙之时装导入模型) · [常见问题](#常见问题) · [异常订单](#备份和异常订单)

## 1. 选客户端

三个版本共用服务端的 `3pFashion.jar`。玩家按游戏版本选择一行，装好表中的加载器和依赖，再把对应目录里的 JAR放进游戏实例的 `mods/`。

| Paper 参考构建 | Java | 客户端需要安装 | 安装包中的模组目录 |
| --- | --- | --- | --- |
| 1.12.2 #1620 | 8 | [Forge 14.23.5.2860](https://files.minecraftforge.net/net/minecraftforge/forge/index_1.12.2.html) | `client/1.12.2-Forge/mods/` |
| 1.20.1 #196 | 17 | [Forge 47.4.32](https://files.minecraftforge.net/net/minecraftforge/forge/index_1.20.1.html) | `client/1.20.1-Forge/mods/` |
| 26.4.1 #91 Beta | 25 | [Fabric Loader 0.20.1](https://fabricmc.net/use/installer/) 和 [Fabric API 0.170.1+26.4.1](https://modrinth.com/mod/fabric-api/version/PBs6hru1) | `client/26.4.1-Fabric/mods/` |

## 2. 装到服务端

1. 解压 `3pFashion-0.10.0.zip`，停掉 [Paper](https://papermc.io/downloads/paper) 服务器。已有时装数据的服先备份，再按下面的目录合并文件，保留自己的商品和价格。
2. 把 `server/plugins/` 下的内容复制进服务器的 `plugins/`。示例模型和商城配置都在 `3pFashion/` 里。
3. 启动服务器，用装好模组的客户端加入。管理员输入 `/fashion info`。首次安装应能看到 3 个模型和已连接的客户端。

```text
plugins/
├── 3pFashion.jar
└── 3pFashion/
    ├── shop.yml
    └── skin-library/
        ├── AuroraCrown.armour
        ├── TideWings.bbmodel
        └── CometBlade.dragonarmourers
```

玩家菜单默认是中文。需要英文菜单时，开服前把安装包 `en/` 下的 `lang.yml`、`wardrobe.yml` 和 `shop.yml` 放进 `plugins/3pFashion/`。已有配置按需合并，部分管理提示仍为中文。

自己编译时，示例文件在源码的 `examples/0.10.0/` 下。将这里的 `shop.yml` 和 `skin-library/` 按上图放好。

## 3. 试穿第一件时装

打开 `/fashion shop`，左键点「极光王冠」，按 F5 就能看到效果。默认只有自己看得到，30 秒后恢复原来的搭配。想提前结束就输入 `/fashion cancel`。

| 想做什么 | 怎么操作 |
| --- | --- |
| 打开时装栏 | 输入 `/fashion`。左键底部的绿宝石进商城，右键看收藏。 |
| 试穿背饰 | 输入 `/fashion try TideWings`。 |
| 看第一人称武器 | 在 1.20.1 或 26.4.1 上空手输入 `/fashion try CometBlade`，切到第一人称挥剑。 |
| 穿上背包里的时装 | 管理员在游戏里输入 `/fashion give TideWings` 可以拿到示例翅膀。在时装栏按 Shift + 左键点击背包里的物品，或拿起它再左键点指定位置。 |
| 隐藏或重新显示 | 右键点已穿戴的格子。隐藏后，装备或手持物品自带的外观可能会显示出来。 |
| 取回或脱下 | 鼠标上没有拿物品时，左键点已穿戴的格子。实物退回背包，需要留出空位。买过的时装回到收藏。 |

## 用点券购买

要开放购买，在服务端安装 [PlayerPoints](https://modrinth.com/plugin/playerpoints/version/Jgohk2ua)。

右键「极光王冠」查看价格。示例售价为 100 点，30 秒内左键点击「确认购买」才会扣点。取消或超时都不扣点。购买成功后输入 `/fashion owned`，左键王冠即可穿戴。以后可以反复穿脱，同一件时装只买一次。收藏里的时装不会顶掉时装栏中存放的实物。

## 自定义商城和槽位

把模型放进 `plugins/3pFashion/skin-library/`，再到 `plugins/3pFashion/shop.yml` 的 `items` 下添加商品。下面是安装包里 `AuroraCrown.armour` 对应的条目。想给王冠改名或调价，直接改这一行就行。

```yaml
items:
  - {skin: 'AuroraCrown', name: '极光王冠', price: 100}
```

以下文件都在 `plugins/3pFashion/` 里。修改后执行 `/fashion reload`，已打开的时装菜单会关闭。

| 文件 | 用途 |
| --- | --- |
| `shop.yml` | `skin` 填模型文件名，去掉后缀并保留大小写。`name` 是显示名，`price` 是正整数点券。每页显示 28 件。 |
| `wardrobe.yml` | 默认 10 个槽位。可设 1 至 6 行，位置从 0 开始。移动时只改 `position`，保留原槽位 ID。副手用 `off-hand`。最后一格供玩家取回已移除槽位里的物品。 |
| `config.yml` | `library` 默认指向插件目录下的 `skin-library/`，也可以填模型库的绝对路径。 |
| `models.yml` | 按文件名指定模型类别。用 `/fashion category TideWings` 查看分类。 |
| `lang.yml` | 修改玩家提示。更新旧服时一并合并商城相关消息。 |

在 `shop.yml` 中，`preview-seconds` 可设为 1 至 600 秒。要让旁人也能看见试穿效果，开启 `public-preview`。

**下架商品时保留模型文件。** 把该商品的 `enabled` 设为 `false`，已购买的玩家还能继续穿。收藏按 `skin` 识别商品，请给新款另取文件名。

玩家默认拥有 `3pfashion.use`、`3pfashion.shop`、`3pfashion.buy`，分别用于时装栏、商城试穿和购买。商品和槽位可分别设置 `permission`。商品权限控制浏览、试穿和购买，已解锁的时装穿戴时检查槽位权限。管理员权限 `3pfashion.admin` 默认授予 OP。

## 让 NPC 和玩家打招呼

1. 在服务端安装适合当前版本的 [Citizens](https://wiki.citizensnpcs.co/Versions)。1.20.1 可参考 [b3200](https://ci.citizensnpcs.co/job/Citizens2/3200/)，26.4.1 可参考 [b4287](https://ci.citizensnpcs.co/job/Citizens2/4287/)。
2. 将安装包里的 `npc/TideKeeper.bbmodel` 放进模型库。把 `npc/npc.yml` 中 `names` 下的 `TideKeeper` 条目合并到 `plugins/3pFashion/npc.yml` 的 `names` 下。
3. 确认 `config.yml` 中的 `entities.enabled` 为 `true`，执行 `/fashion reload`，再用 `/npc create TideKeeper --type PLAYER` 创建接待员。
4. 从 6 格外走进 4 格内，保持视线通畅，他就会转向你招手。等他挥完手，用主手右键点他，他会点头。退到 6 格外，他会鞠躬。再次触发招手需要离开后重新靠近，冷却时间为 20 秒。

如果有多个同名 NPC，可在 `npcs` 下用数字 ID 分别配置。ID 规则优先。动作可填全名 `animation.keeper.greet` 或简称 `greet`。示例还包含 `idle`、`nod` 和 `bow`。

## 从龙之时装导入模型

支持 `.armour`、`.dragonarmourers` 和内嵌 PNG 贴图的 `.bbmodel`。模型会按需发给客户端，请确认你有权将素材分发给玩家。旧商城购买记录、容器库存和 `entityData` 中单独保存的实体或方块数据需要另行迁移。

1. 将旧模型、`skin.yml` 和可选的 `shop.yml` 复制到同一目录，保留原有文件夹结构。打开 `plugins/3pFashion/migration.yml`，把 `directory` 指向这份副本。默认路径是相对于插件目录的 `../DragonArmourers`。`models` 默认指向旧目录下的 `skin-library`。两项都可以填绝对路径。
2. 输入 `/fashion migrate check`。先看 `plugins/3pFashion/legacy/report.txt` 中的重名、缺失文件、物品描述、实体名称和价格。这一步只生成报告。
3. 核对后执行 `/fashion migrate apply <方案号>`，把 `<方案号>` 换成报告对应的 16 位编号。文件变化后请重新核对。相同模型直接复用，重名且内容不同的保留本服版本，新文件放进 `legacy/<方案号>/models/`。
4. 取一件带 `skin` 的装备和一件只靠物品描述识别的装备，分别穿戴、取回并重新登录。要停用导入的模型和规则，用 `/fashion migrate off`。原目录和导入文件都会保留。

装备优先读取字符串 `skin`。1.12.2 和 1.20.1 从物品 NBT 读取，26.4.1 从 `minecraft:custom_data` 读取。没有标签时，插件再按旧 `skin.yml` 的规则匹配物品描述（Lore），忽略颜色和首尾空白，整行匹配。多条规则指向不同模型时跳过该物品。本服已有的实体规则优先。

旧价目默认只供核对。确认 `Price` 和 `Unit` 对应的金额可直接按点券计价后，在新 `shop.yml` 里开启 `import-prices-as-points` 并执行 `/fashion reload`。手动配置的商品优先，可以用单品的 `enabled: false` 屏蔽旧价目。

## 常见问题

**能打开时装栏，却看不到外观。** 先用 `/fashion info` 看模型数量和客户端连接数。模型为 0 时检查 `skin-library/` 和 `library` 路径。客户端为 0 时检查玩家安装的模组版本。用 `/fashion inspect <玩家名>` 查看外观来源，或用 `/fashion view <玩家名>` 只读查看时装栏。

**看不到第一人称袖口。** 在 1.20.1 和 26.4.1 上，左右袖口要分别放在 `left_arm` 和 `right_arm` 分组中。整个模型共用一个 `root` 时，客户端无法单独画出袖口。

**商城提示模型正在加载。** 等模型显示后再确认，这次尝试不会扣点。1.12.2 请在上架前逐件检查显示效果。

## 备份和异常订单

停服后一起备份插件目录、外置模型库、玩家数据和 PlayerPoints 存储。每份存档只供一个服务端写入。跨游戏版本升级前，先在原版本取回时装栏里的实物，按服务端的升级流程迁移背包。不要直接跨版本复制时装栏的二进制存档。降级前先脱下收藏时装，并保留同一时间点的完整备份。

- **时装栏锁定**　保留 `wardrobe/` 下的 `.dat` 和 `.pending`，对照背包和日志核实物品去向。情况不明时从同一份备份恢复，避免重复补发。
- **购买中断**　订单和收藏保存在 `collections/`。有待核对订单时，插件会暂停该玩家的新购买。用 `/fashion orders <玩家名或UUID>` 查看待核对订单和最近五次解锁。离线玩家请用 UUID。

对照 PlayerPoints 流水核对玩家、时间和金额，确认扣款结果后，在**服务端控制台**处理对应订单。

| 核对结果 | 控制台命令 | 效果 |
| --- | --- | --- |
| 已扣点 | `fashion settle <玩家UUID> <订单UUID> paid` | 补记解锁 |
| 确认未扣点 | `fashion settle <玩家UUID> <订单UUID> unpaid` | 关闭订单 |

两条命令都不会扣点或退款。无法确认时，保留待核对状态。实物存取问题按时装栏锁定流程处理。
