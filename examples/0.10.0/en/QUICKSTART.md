# 3pFashion 0.10.0 quick start

Try on a crown in a vanilla chest menu, keep it in a permanent collection, and equip wings or a weapon without changing combat stats. The Paper plugin manages storage and purchases. A matching client mod is required to see the models.

Paths refer to the release ZIP. If building from source, take the three sample assets from `examples/0.10.0/skin-library/` and the sample shop from `examples/0.10.0/shop.yml`.

## Install on a test server

1. Stop a separate [Paper](https://papermc.io/downloads/paper) test server. Copy the contents of `server/plugins/` to its `plugins/` directory. Keep the included model library and shop configuration with the JAR. On an existing installation back up and merge the files manually.
2. The default menus are Chinese. For English player menus, copy `lang.yml`, `wardrobe.yml` and `shop.yml` from this `en/` folder into `plugins/3pFashion/` before starting the server. Admin messages may still be in Chinese.
3. Pick one row below. Install its loader and dependencies and copy only the JAR from the matching `client/<version>-<loader>/mods/` folder to the client's `mods/`. All three 0.10.0 client builds use protocol 3.
4. For purchases, install [PlayerPoints](https://modrinth.com/plugin/playerpoints/version/Jgohk2ua) on the test server with its own test database. Try-on works without it. No internal currency is created. Paper, loaders, Fabric API and PlayerPoints are separate downloads.

| Tested server | Java | Client requirements |
| --- | --- | --- |
| Paper 1.12.2 build 1620 | 8 | [Forge 14.23.5.2860](https://files.minecraftforge.net/net/minecraftforge/forge/index_1.12.2.html) |
| Paper 1.20.1 build 196 | 17 | [Forge 47.4.32](https://files.minecraftforge.net/net/minecraftforge/forge/index_1.20.1.html) |
| Paper 26.4.1 build 91, beta | 25 | [Fabric Loader 0.20.1](https://fabricmc.net/use/installer/) and [Fabric API 0.170.1+26.4.1](https://modrinth.com/mod/fabric-api/version/PBs6hru1) |

One server JAR supports all three tested pairs. Use matching game versions. No Core3p, DragonCore, JW or NPC plugin is required. Check `/fashion info` after joining with the mod. A fresh test install has three models.

## Try the shop

- Open `/fashion shop`. Left-click **Aurora Crown** for a private 30-second preview. Press F5 to see it. Use `/fashion cancel` or wait for your current outfit to return.
- To test payments on a new test account, run `points give PlayerName 250` from the isolated test console. Right-click the crown. Check the 100-point price, cancel once, then repeat and left-click **Confirm purchase**. Confirmation expires after 30 seconds. Expect 150 points and one permanent unlock.
- Open `/fashion owned` and left-click the crown to equip it. In `/fashion`, right-click its slot to hide or show it. Left-click to return it to the collection. No tradable copy is created.
- As an admin, run `/fashion give TideWings` and `/fashion give CometBlade`. Shift + left-click each inventory item in the wardrobe. Reconnect to verify the crown, wings, weapon and remaining balance.
- Physical items stay in the wardrobe until retrieved. Left-click an occupied slot with an empty cursor to retrieve one. Leave inventory space. A collection item will never replace a stored physical item.

## Configure

The ten default slots have stable IDs in `wardrobe.yml`. Keep the IDs when moving slots. `off-hand` is reserved for the left-hand weapon. Use `models.yml` to override categories. The shop uses exact filenames without extensions as persistent IDs. Never reuse a sold ID for a different product. Removing an offer leaves its existing unlocks intact. The model must stay available to render it.

Prices are positive integer points. Set `preview-seconds` from 1 to 600. Public previews are disabled by default. Player permissions are `3pfashion.use`, `3pfashion.shop` and `3pfashion.buy`. Individual offers and slots accept a `permission` key. Admins use `3pfashion.admin`. Run `/fashion reload` after editing. Use `/fashion view PlayerName` for a read-only inspection.

## Import existing models

Use a copy of assets you can distribute to clients. Clients download models as needed. Set `directory` and `models` in `migration.yml`. Defaults are `../DragonArmourers` relative to the plugin folder and `skin-library` inside that source directory.

Run `/fashion migrate check` and inspect `legacy/report.txt` for missing assets, conflicts, item lore, entity names and prices. Run `/fashion migrate apply <plan-id>` using the 16-character ID shown after the check. A changed plan requires review again. Matching files are reused. New assets go to `legacy/<plan-id>/models/`. The source stays untouched. Use `/fashion migrate off` to disable the imported layer without deleting the archive.

Explicit string `skin` values take priority over imported `skin.yml` lore rules. A physical item keeps its original data when retrieved. Check the old price unit before opting in to `import-prices-as-points`. Paid accounts, container inventories and per-entity storage are outside this import.

## Recover safely

Back up the plugin folder, external models, player data and PlayerPoints storage at the same point in time. Each wardrobe and collection has one server writer. Retrieve physical items on the original version before migrating between game versions. Never copy raw wardrobe files between versions or discard a pending file.

If payment is uncertain, purchases for that player pause. Use `/fashion orders <player-or-UUID>` and compare the pending order with the provider's records. Use a UUID for offline players. Only after verifying the actual charge, run `fashion settle <player-UUID> <order-UUID> paid` in the console to record the unlock, or `unpaid` to close a confirmed unpaid order. Neither option retries a charge or issues a refund. A locked physical wardrobe requires a separate check of `wardrobe/` and player inventory data.

## First person and the optional NPC

On 1.20.1 and 26.4.1, switch to first person, leave your hand empty and run `/fashion try CometBlade`. Swing, cancel, and verify that your original hand returns. Arm cosmetics use separate `left_arm` and `right_arm` roots. Whole-body meshes with a single root cannot be separated into sleeves.

1. Install a [compatible Citizens build](https://wiki.citizensnpcs.co/Versions). Our tests used [b3200](https://ci.citizensnpcs.co/job/Citizens2/3200/) on 1.20.1 and [b4287](https://ci.citizensnpcs.co/job/Citizens2/4287/) on 26.4.1.
2. Copy `npc/TideKeeper.bbmodel` from the release root into the model library. Merge the entry under `names` from `npc/npc.yml` into `plugins/3pFashion/npc.yml`. Keep `entities.enabled` on and run `/fashion reload`.
3. Create a Citizens player NPC with `/npc create TideKeeper --type PLAYER`. Start more than six blocks away. Walk within four blocks with a clear line of sight, wait for the wave, right-click with the main hand for a nod, then leave the six-block radius for a bow. The greeting cooldown is 20 seconds.
4. Numeric NPC IDs take precedence over names. Clips accept full names such as `animation.keeper.greet` or the final segment. Facing and one-shot playback are viewer-specific. On modern clients a queued clip waits up to 200 client ticks for the model.

## Scope

The two modern builds were tested in game with Paper, PlayerPoints and Citizens PLAYER NPCs. On 1.12.2 this release has server-side integration tests and client compilation, model and animation checks. The legacy client was not visually retested in this release. The newer clients use static chest previews and wait for model decoding before a charge. Test custom UIs, complex weights, expressions, special attachment points and rendering mods on a staging server before enabling purchases. Non-player entity types and shared multi-server storage are outside the tested scope.
