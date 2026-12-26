# 3pFashion 0.10.0 接入说明

外部插件使用完整 `3pFashion.jar` 作为 provided 编译依赖，在 plugin.yml 添加 `softdepend: [3pFashion]`。全部 API 在 Bukkit 主线程调用。

```java
FashionAPI api = Bukkit.getServicesManager().load(FashionAPI.class);
if (api != null) {
    String exactSkin = api.getItemSkin(item);
    ItemStack copy = api.setItemSkin(item, "AuroraCrown");
    Set<String> available = api.getSkins();
    Map<String, String> slots = api.getEquippedSkins(player);
    api.updatePlayer(player);
    api.setEntitySkins(armorStand, Arrays.asList("TideWings"));
    api.clearEntitySkins(armorStand);
}
```

- `getItemSkin` 返回物品的精确字符串 `skin`，包括新版本的 `minecraft:custom_data`。只有 `resolveItemSkin` 在缺少标签时还会查询已启用的旧 Lore 规则。
- `setItemSkin` 返回副本，保留其它 NBT、物品数量、名称与 Lore。传入 `null` 清除 skin。未知模型会抛出 IllegalArgumentException。
- `getSkinCategory` 查询模型的有效冲突类别。
- `getEquippedSkins` 返回当前生效来源快照，不可修改。
- `updatePlayer` 使缓存失效，下一次扫描重算。外部状态改变后主动调用。
- 实体 API 只用于非玩家 LivingEntity，UUID 绑定保存到 `entity-bindings.yml`，跨卸载和重启保留。清除后恢复 `entities.yml` 名称规则。写入失败抛出异常，不静默忽略。

## Citizens 人形 NPC 动作

用 `npc.yml` 或名字规则为已生成的 Citizens PLAYER NPC 绑定带动画的 BBModel。观看者安装配套客户端，并且已收到该 NPC 的穿戴信息后，可在主线程调用下面的接口。

```java
FashionAPI api = Bukkit.getServicesManager().load(FashionAPI.class);
if (api != null && viewer.isOnline()) {
    boolean sent = api.playNpcAction(viewer, npcEntity, "animation.keeper.greet", true);
}
```

`npcEntity` 为当前 Citizens NPC 对应的 Bukkit `LivingEntity`。`true` 表示仅在该观看者的画面中转向他。返回值表示服务端是否已发送指令，不保证客户端已渲染。模型缺失、动作不存在、实体不在视野或上下文已过期时返回 `false`。支持 `greet` 这样的末段短名。不要在每个 tick 重复发送，新的有效动作会替换当前动作。

高版本客户端按观察者和实体分开计时。下载完成后才开始播放，等待超过 200 个客户端刻则丢弃。只有收到指令的模型会叠加动画轨道。协议 3 的动作能力位为 `0x02`，动作包为 `10`，按顺序写入后端 UUID、实体 UUID、模型 SHA-256 字符串、片段名和转向布尔值。UUID 使用两个 long，字符串使用 Java 的 `writeUTF`。

## 独立时装栏

需 0.8.0 及以上服务端，在 Bukkit 主线程传入在线玩家。入口可以是菜单按钮或 NPC。有自己的 InventoryClickEvent 时先取消原点击，再调度到下一个 tick 打开。

```java
FashionAPI api = Bukkit.getServicesManager().load(FashionAPI.class);
if (api != null && player.isOnline()) {
    Map<String, ItemStack> stored = api.getWardrobeItems(player);
    Set<String> hidden = api.getHiddenWardrobeSlots(player);
    Map<String, String> visible = api.getEquippedSkins(player);
    boolean opened = api.openWardrobe(player);
}
```

- `openWardrobe` 遵循开关、权限、在线状态与数据保护检查。打开成功才返回 true。
- `getWardrobeItems` 以配置的槽位 ID 为键，例如 `head`。包括已隐藏、已停用和等待领取的旧槽位，返回只读映射与物品副本。无存档、离线、关闭或数据保护时可返回空集合，不能据此发放补偿。
- `getHiddenWardrobeSlots` 仅列出玩家主动隐藏的 ID。模型缺失、分类变化、权限不足或同类被覆盖都可能使一件未隐藏的物品不显示。
- `getEquippedSkins` 返回各来源最终入选的模型。事件候选及 API 中的自带槽位使用 `wardrobe:head`、`wardrobe:off-hand` 等来源键。协议 3 发给客户端时把副手转换为已有的 `off-hand`。
- 不用取出的副本作为结算凭据。预览、购买与实物存取应分开，改变事件候选不会从背包扣取物品。

## ILOCore 饰品快照

配套 ILOCore 的 `getJewelryModule().getEquippedSnapshot(UUID)` 返回不可修改的 `Map<String, ItemStack>`，键为 `背包ID:槽位`，物品均为副本。仅限 Bukkit 主线程。离线、保护/恢复中的玩家返回空快照。读取已加载数据，打开的可编辑 JW 窗口覆盖对应背包，忽略只读查看窗口、挡板及无效装备。不触发加载、保存或属性重算。

## 玩家最终时装更新事件

```java
@EventHandler
public void onFashion(FashionUpdateEvent event) {
    // 可添加、移除候选，不修改玩家物品或属性。
    event.getCandidates().put("api:title", "TideWings");
}
```

事件在来源装备发生变化或 `updatePlayer` 使缓存失效后触发，随后统一做资源校验、去重、类别冲突处理。`selection.priority` 决定来源优先级。不要在监听器里再次调用 `getEquippedSkins` 或 `updatePlayer` 造成重入。

## 试穿、购买与收藏

服务端 0.9.0 起提供以下接口。外部按钮或 NPC 的点击回调可在下一 tick 选择其中一个动作。请先检查 API 版本及玩家在线状态。

```java
FashionAPI api = Bukkit.getServicesManager().load(FashionAPI.class);
if (api != null && player.isOnline()) {
    String skin = "AuroraCrown";
    if (api.getOwnedSkins(player).contains(skin)) {
        api.equipOwned(player, skin, "head");
    } else {
        api.requestPurchase(player, skin);
    }
}
```

| 方法 | 行为 |
| --- | --- |
| `openShop(player)`、`openCollection(player)` | 打开原版商城或收藏并检查权限。 |
| `tryOn(player, skin)`、`cancelTryOn(player)` | 使用与商城相同的限时预览。取消恢复当前穿搭。 |
| `requestPurchase(player, skin)` | 返回 true 只代表确认窗口已打开。扣点须由玩家左键确认。外部插件无需另扣一次。 |
| `getOwnedSkins(player)` | 返回永久解锁的模型名。离线、读取异常也可能返回空集合。 |
| `getEquippedCollection(player)` | 返回收藏占用的槽位 ID 和模型名，包括隐藏位。实物仍用 `getWardrobeItems` 读取。 |
| `equipOwned(player, skin, slotId)` | 指定稳定槽位 ID，传 null 自动选位。优先空槽，可替换收藏，禁止覆盖实物。 |

商城使用 `3pfashion.shop` 和 `3pfashion.buy`，还检查 `3pfashion.use`、槽位及单品权限。有效购买须有兼容客户端和 PlayerPoints。试穿只改变外观，不写入实物或收藏。隐藏、试穿和 `FashionUpdateEvent` 的候选不能用作购买凭据。
