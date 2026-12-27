# 从源码构建 3pFashion

服务端、三个客户端分别构建。命令以仓库根目录为工作目录，请为每组命令切换相应的 JDK 和 Gradle。客户端编译会自动加入 `shared/src/main/java`，1.20.1 和 26.4.1 还会加入 `clients/common/src/main/java`。首次运行需要联网下载编译依赖。

| 模块 | 实测工具 | 构建命令 | 成品位置 |
| --- | --- | --- | --- |
| Paper 插件 | JDK 8，Maven 3.9.16 | `mvn -B -ntp package` | `target/3pFashion.jar` |
| Forge 1.12.2 | JDK 8，Gradle 4.10.3，ForgeGradle 3.0.197 | `gradle -p clients/forge1122 build` | `clients/forge1122/build/libs/` |
| Forge 1.20.1 | JDK 17，Gradle 8.14.3，ForgeGradle 6.0.54 | `gradle -p clients/forge1201 build` | `clients/forge1201/build/libs/` |
| Fabric 26.4.1 | JDK 25，Gradle 9.8.0，Loom 1.19.7 | `gradle -p clients/fabric2641 build` | `clients/fabric2641/build/libs/` |

1.12.2 如有已缓存的 Maven 格式依赖，可用 `-PlocalRepository=/path/to/local/maven-repo`。可选 `-PuseChinaMirror` 增加阿里云公共仓库。客户端不要安装开发映射包、源代码包或测试类。发布的三个模组文件名含游戏版本和加载器名。

## 回归测试

在仓库根目录执行 `mvn test` 即可运行服务端测试。下面的命令会额外检查示例商城的三个模型。

```sh
mvn test "-Dfashion.library=examples/0.10.0/skin-library" "-Dfashion.expectedModels=3"
```

检查自己的模型库时，把 `fashion.library` 换成模型目录，把 `fashion.expectedModels` 改成目录里的有效模型数。此项检查按客户端的默认格式支持范围加载文件。

- 1.20.1 和 26.4.1 的 `build` 都运行通信、手持、手臂、动作和模型测试。可执行 `gradle -p clients/forge1201 checkOutfits -Plibrary=/absolute/path/to/models -Pcount=3` 校验一个模型目录，Fabric 替换项目路径即可。1.12.2 的 `checkOutfits` 只检查 BBModel，默认读取示例。
- 把 `examples/0.10.0/skin-library/` 和 `shop.yml` 放进测试服插件目录。按[安装指南](examples/0.10.0/README.zh-CN.md)检查试穿、取消、购买确认、重登、左右手和 NPC 动作。购买测试请使用独立的 PlayerPoints 数据库。

## 重新生成示例

装有 JDK 和 Node.js 的环境可以从原始定义重建四个示例。以下命令输出到 `target`，不修改仓库中的原件。

```sh
mkdir -p target/demo
javac -encoding UTF-8 -d target/demo tools/wardrobe-demo/CrownFixture.java tools/wardrobe-demo/ShopFixtures.java
java -Djava.awt.headless=true -cp target/demo ShopFixtures target/demo/skin-library
node tools/wardrobe-demo/TideKeeper.cjs target/demo/npc
```

## Building in English

Start in the repository root. Select the JDK and build tool in the table for each module, then run the command in that row. Gradle and Maven are installed separately. The client subprojects share source files and must remain in this layout. The [English installation guide](examples/0.10.0/en/QUICKSTART.md) lists the required loaders and explains where to place the finished JARs and sample files.
