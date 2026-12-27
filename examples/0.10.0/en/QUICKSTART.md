# Set up 3pFashion 0.10.0

[Download the install ZIP](https://github.com/SanPi233/3pFashion/releases/download/v0.10.0/3pFashion-0.10.0.zip) · [中文安装指南](../README.zh-CN.md)

Install the Paper plugin on your server and the matching mod on each player's client. You can then try on the included crown, wings and sword for free.

[Shop and slots](#customize-your-shop-and-wardrobe) · [NPC greeter](#add-an-npc-greeter) · [Model import](#import-models-from-dragonarmourers) · [Troubleshooting](#troubleshooting) · [Order recovery](#backups-and-interrupted-purchases)

## 1. Choose a client mod

All three server versions use the same `3pFashion.jar`. Find your Minecraft version below, install the loader and any API listed in that row, then copy the JAR from the matching folder into your game instance's `mods/` folder.

| Reference Paper build | Java | Install on the client | Mod folder in the ZIP |
| --- | --- | --- | --- |
| 1.12.2 #1620 | 8 | [Forge 14.23.5.2860](https://files.minecraftforge.net/net/minecraftforge/forge/index_1.12.2.html) | `client/1.12.2-Forge/mods/` |
| 1.20.1 #196 | 17 | [Forge 47.4.32](https://files.minecraftforge.net/net/minecraftforge/forge/index_1.20.1.html) | `client/1.20.1-Forge/mods/` |
| 26.4.1 #91 Beta | 25 | [Fabric Loader 0.20.1](https://fabricmc.net/use/installer/) and [Fabric API 0.170.1+26.4.1](https://modrinth.com/mod/fabric-api/version/PBs6hru1) | `client/26.4.1-Fabric/mods/` |

## 2. Install the plugin and English menus

1. Unzip `3pFashion-0.10.0.zip` and stop your [Paper server](https://papermc.io/downloads/paper). If you're upgrading, back up your data and merge the files below to keep your current models, prices and permissions.
2. Copy the contents of `server/plugins/` into your server's `plugins/` folder. Include `shop.yml` and `skin-library/` to get the three sample items.
3. **For English menus**, copy `lang.yml`, `wardrobe.yml` and `shop.yml` from `en/` into `plugins/3pFashion/`. On a fresh install, replace the sample `shop.yml` with the English one. Some admin messages remain in Chinese.
4. Start the server and join with the mod installed. As an operator, run `/fashion info`. A fresh install should show three models and a connected client.

```text
plugins/
├── 3pFashion.jar
└── 3pFashion/
    ├── lang.yml
    ├── wardrobe.yml
    ├── shop.yml
    └── skin-library/
        ├── AuroraCrown.armour
        ├── TideWings.bbmodel
        └── CometBlade.dragonarmourers
```

Building from source? The sample files, including the `en/` folder, are in `examples/0.10.0/`.

## 3. Try on the crown

Run `/fashion shop`, left-click **Aurora Crown** and press F5 to see it on your character. By default only you can see the preview. Your outfit returns after 30 seconds, or you can run `/fashion cancel` to end the preview early.

| Action | How to do it |
| --- | --- |
| Open the wardrobe | Run `/fashion`. Left-click the emerald to shop or right-click it to open your collection. |
| Try on wings | Run `/fashion try TideWings`. |
| Swing a sword in first person | On 1.20.1 or 26.4.1, select an empty hotbar slot and run `/fashion try CometBlade`. Switch to first person and swing. |
| Equip an inventory item | As an operator, run `/fashion give TideWings` in game to get a sample. Open the wardrobe and Shift-click the wings in your inventory with the left mouse button, or pick them up and left-click the Back slot. |
| Hide or show a cosmetic | Right-click its slot. Hiding it may reveal a cosmetic on your armor or held item. |
| Take an item off | Left-click its slot with an empty cursor. Physical items need a free space in your inventory. Purchased cosmetics return to your collection. |

## Enable purchases

Install [PlayerPoints](https://modrinth.com/plugin/playerpoints/version/Jgohk2ua) on the server to enable purchases. Previews are free.

Right-click **Aurora Crown** in the shop to see the price. The sample crown costs 100 points. Left-click **Confirm purchase** within 30 seconds to spend the points. Cancel or let the confirmation expire to leave your balance unchanged.

Open `/fashion owned` and left-click the crown to wear it. The unlock is permanent, so you can equip it again at any time. A collection item cannot replace a physical item stored in the wardrobe.

## Customize your shop and wardrobe

Place your model in `plugins/3pFashion/skin-library/` and add it to the `items` list in `plugins/3pFashion/shop.yml`. Here's the existing entry for `AuroraCrown.armour`. Edit its `name` or `price` in place to rename the crown or change its price.

```yaml
items:
  - {skin: 'AuroraCrown', name: 'Aurora Crown', price: 100}
```

The files below are in `plugins/3pFashion/`. Run `/fashion reload` to apply changes. This closes open wardrobe and shop menus.

| File | Settings |
| --- | --- |
| `shop.yml` | Under `items`, set `skin` to the exact filename without the extension. Use `name` for the display name and a positive whole number for `price`. Each page holds 28 items. |
| `wardrobe.yml` | The default layout has 10 slots. Use 1–6 rows and count positions from zero. Change `position` to move a slot and keep its ID. Use `off-hand` for the off hand. The last cell lets players retrieve items from removed slots. |
| `config.yml` | `library` defaults to `skin-library/` inside the plugin folder. You can also use an absolute path. |
| `models.yml` | Override a model's category by filename. Check the result with `/fashion category TideWings`. |
| `lang.yml` | Edit player messages. When upgrading, merge the shop messages into your existing file. |

In `shop.yml`, set `preview-seconds` to a value from 1 to 600. Turn on `public-preview` to let other players see previews.

**To retire an item**, set `enabled: false` on its shop entry and keep the model file. Existing owners can still wear it. The collection uses `skin` to identify purchases, so give each new design a unique filename.

Players have `3pfashion.use`, `3pfashion.shop` and `3pfashion.buy` by default. These cover the wardrobe, shop previews and purchases. Set `permission` on an offer to restrict who can see, preview and buy it. Set `permission` on a slot to restrict who can equip items there, including items they already own. Operators have `3pfashion.admin` by default.

## Add an NPC greeter

1. Install a [Citizens build for your server](https://wiki.citizensnpcs.co/Versions). The example was tested with [build 3200](https://ci.citizensnpcs.co/job/Citizens2/3200/) on 1.20.1 and [build 4287](https://ci.citizensnpcs.co/job/Citizens2/4287/) on 26.4.1.
2. Copy `npc/TideKeeper.bbmodel` from the ZIP into your model library. Merge the `TideKeeper` entry under `names` in `npc/npc.yml` into the same section of `plugins/3pFashion/npc.yml`.
3. Check that `entities.enabled` is `true` in `config.yml`. Run `/fashion reload` and then `/npc create TideKeeper --type PLAYER`.
4. Start more than six blocks away and walk within four blocks with a clear line of sight. TideKeeper turns to face you and waves. After the wave, right-click with your main hand for a nod. Walk more than six blocks away for a bow. To trigger another wave, leave and return after the 20-second cooldown.

To give two NPCs with the same name different actions, set their numeric IDs under `npcs`. ID rules take precedence. You can use full animation names such as `animation.keeper.greet` or short names such as `greet`. The example also has `idle`, `nod` and `bow`.

## Import models from DragonArmourers

3pFashion reads `.armour` and `.dragonarmourers` files, plus `.bbmodel` files with embedded PNG textures. Clients download models as needed, so use assets you can distribute to players. Plan separately for old purchase histories, container inventories and individual entity or block records in `entityData`.

1. Copy the old models, `skin.yml` and optional `shop.yml` into a separate folder, keeping the original directory structure. In `plugins/3pFashion/migration.yml`, point `directory` to that copy. It defaults to `../DragonArmourers` relative to the plugin folder. The `models` setting defaults to `skin-library` inside the old directory. Both settings accept absolute paths.
2. Run `/fashion migrate check`. Review `plugins/3pFashion/legacy/report.txt` for missing models, name conflicts, item lore, entity names and prices. This step only writes a report.
3. Run `/fashion migrate apply <plan-id>` with the 16-character ID from the check. If the files change, review the new report first. The importer reuses identical files, keeps your current model on a name conflict and stores new files under `legacy/<plan-id>/models/`.
4. Equip and retrieve an item with a `skin` tag and another identified only by lore. Reconnect to check both. To disable the imported models and rules, run `/fashion migrate off`. This keeps the source files and the imported copies.

An item's string `skin` tag takes priority. It lives in item NBT on 1.12.2 and 1.20.1 and in `minecraft:custom_data` on 26.4.1. For items without this tag, the plugin matches a whole lore line against `skin.yml` after stripping colors and trimming whitespace. It skips ambiguous matches. Your current entity rules take priority over imported ones.

Check `Price` and `Unit` before turning on `import-prices-as-points` in the new `shop.yml`. Enable it only when the old amounts already match your point prices, then run `/fashion reload`. Your own offers take priority. Set `enabled: false` on an individual entry to block an imported price.

## Troubleshooting

**The menu opens but the model is invisible.** Run `/fashion info`. If the model count is zero, check the `library` path and `skin-library/`. If the client count is zero, check the player's game and mod versions. Use `/fashion inspect <player>` to see where a cosmetic comes from or `/fashion view <player>` for a read-only view of their wardrobe.

**Sleeves are missing in first person.** On 1.20.1 and 26.4.1, give the sleeves separate `left_arm` and `right_arm` groups. The client cannot isolate them from a single `root` mesh.

**The shop says the model is still loading.** Wait for it to appear and try again. No points are taken while you wait. On 1.12.2, check how each item looks before putting it on sale.

## Backups and interrupted purchases

Stop the server and back up the plugin folder, any external model library, player data and PlayerPoints storage together. Only one server should write to a save. Before changing Minecraft versions, retrieve physical items on the original version and upgrade inventories with the server. Keep binary wardrobe files on their original game version. Before downgrading, unequip collection items and keep a complete backup.

- **Locked wardrobe** — Keep the `.dat` and `.pending` files in `wardrobe/`. Compare them with the player's inventory and server logs before replacing any items. If you cannot tell where an item went, restore the matching backup set.
- **Interrupted purchase** — The `collections/` folder holds unlocks and orders. A pending order pauses purchases for that player. Run `/fashion orders <player-or-UUID>` to see the pending order and the five most recent unlocks. Use a UUID for an offline player.

Match the player, time and amount against PlayerPoints records. Once you know whether the player was charged, use the **server console** to settle the order.

| Verified outcome | Console command | Result |
| --- | --- | --- |
| Points were deducted | `fashion settle <player-UUID> <order-UUID> paid` | Grants the unlock |
| No points were deducted | `fashion settle <player-UUID> <order-UUID> unpaid` | Closes the order |

Neither command charges or refunds points. If the payment is uncertain, leave the order pending. For missing physical items, follow the locked wardrobe steps above.
