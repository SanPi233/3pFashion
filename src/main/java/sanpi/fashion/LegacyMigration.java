package sanpi.fashion;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.logging.Level;
import java.util.stream.Stream;

/** Imports only model files, skin.yml and old shop prices. No original files are rewritten. */
final class LegacyMigration {
    static final class Plan {
        final LegacyRules rules;
        final Map<String,ModelLibrary.Asset> copies=new LinkedHashMap<>();
        final String id,document,summary,report;
        Plan(LegacyRules rules,Map<String,ModelLibrary.Asset> add,int same,int conflicts) {
            this.rules=rules;copies.putAll(add);
            document=rules.yaml();
            summary="新增 "+add.size()+"，复用 "+same+"，同名冲突 "+conflicts+"，Lore "+rules.lore.size()+
                    "，实体 "+rules.entities.size()+"，价格 "+rules.prices.size()+"，提示 "+rules.notes.size();
            StringBuilder body=new StringBuilder("3pFashion 龙之时装迁移预检\n").append(summary)
                    .append("\n原价格单位 ").append(rules.unit.isEmpty()?"未指定":rules.unit)
                    .append("\n原价仅作参考，shop.yml 显式开启 import-prices-as-points 才会作为点券价上架。\n");
            for(String note:rules.notes)body.append("! ").append(note).append('\n');
            rules.lore.forEach((k,v)->body.append("Lore  ").append(k).append(" -> ").append(v).append('\n'));
            rules.entities.forEach((k,v)->body.append("实体  ").append(k).append(" -> ").append(v).append('\n'));
            rules.prices.forEach((k,v)->body.append("旧价  ").append(k).append("  ").append(v).append('\n'));
            rules.required.forEach((name,hash)->body.append(add.containsKey(name)?"新增  ":"复用  ").append(name).append("  ").append(hash).append('\n'));
            id=ModelLibrary.sha256((document+"\n"+body).getBytes(StandardCharsets.UTF_8)).substring(0,16);
            report=body.append("\n方案 ").append(id).append('\n').toString();
        }
        void stage(Path folder)throws IOException{
            Files.createDirectories(folder);
            Path target=folder.resolve(id);
            if(Files.exists(target,LinkOption.NOFOLLOW_LINKS)){
                if(!Files.isDirectory(target,LinkOption.NOFOLLOW_LINKS)
                    ||!Arrays.equals(Files.readAllBytes(target.resolve("converted.yml")),document.getBytes(StandardCharsets.UTF_8)))
                    throw new IOException("同一方案内容已在外部改动，未覆盖");
                for(ModelLibrary.Asset asset:copies.values()){
                    Path path=modelPath(target,asset);
                    if(!Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS)||Files.size(path)!=asset.bytes.length ||
                            !ModelLibrary.sha256(Files.readAllBytes(path)).equals(asset.hash))
                        throw new IOException("已暂存模型被改动，未覆盖 "+asset.name);
                }
                return;
            }
            Path tmp=Files.createTempDirectory(folder,"staging-");
            Files.createDirectory(tmp.resolve("models"));
            for(ModelLibrary.Asset asset:copies.values()){
                Path path=modelPath(tmp,asset);
                Files.write(path,asset.bytes,StandardOpenOption.CREATE_NEW);
                if(!ModelLibrary.sha256(Files.readAllBytes(path)).equals(asset.hash))throw new IOException("模型复制后不匹配");
            }
            Files.write(tmp.resolve("converted.yml"),document.getBytes(StandardCharsets.UTF_8),StandardOpenOption.CREATE_NEW);
            Files.write(tmp.resolve("report.txt"),report.getBytes(StandardCharsets.UTF_8),StandardOpenOption.CREATE_NEW);
            Files.move(tmp,target,StandardCopyOption.ATOMIC_MOVE);
        }
        private static Path modelPath(Path root,ModelLibrary.Asset a)throws IOException{
            Path parent=root.resolve("models"),file=parent.resolve(a.name+"."+a.extension).normalize();
            if(!parent.equals(file.getParent()))throw new IOException("模型文件名异常");
            return file;
        }
    }

    private final FashionPlugin plugin;
    private final Path data,folder;
    private boolean working;
    LegacyMigration(FashionPlugin plugin){
        this.plugin=plugin;data=plugin.getDataFolder().toPath().toAbsolutePath().normalize();
        folder=data.resolve("legacy");
    }
    static Plan plan(Path source,Path models,ModelLibrary original,Set<String> existing)throws Exception{
        if(!Files.isDirectory(source))throw new IOException("未找到旧插件目录，请检查 migration.yml");
        Path items=source.resolve("skin.yml"),pricing=source.resolve("shop.yml");
        boolean files=Files.isDirectory(models);
        if(!files&&!Files.isRegularFile(items)&&!Files.isRegularFile(pricing))throw new IOException("未找到可迁移内容");
        ModelLibrary old=files?new ModelLibrary(models):null;
        Map<String,ModelLibrary.Asset> copy=new LinkedHashMap<>();
        Map<String,String> names=new LinkedHashMap<>();
        original.assets.forEach((name,a)->names.put(name,a.hash));
        Set<String> localNames=new HashSet<>(original.assets.keySet());
        List<String> warnings=new ArrayList<>();
        int same=0,conflicts=0;
        if(old!=null){
            for(String issue:old.errors)warnings.add("旧库 "+issue);
            for(String key:old.duplicates){names.remove(key);conflicts++;}
            for(ModelLibrary.Asset asset:old.assets.values()){
                String hash=names.get(asset.name);
                if(original.rejected.contains(asset.name)||hash!=null&&!hash.equals(asset.hash)){
                    conflicts++;names.remove(asset.name);warnings.add("保留本服模型，跳过同名旧款 "+asset.name);continue;
                }
                if(hash!=null){same++;continue;}
                copy.put(asset.name,asset);names.put(asset.name,asset.hash);
            }
            for(String bad:old.rejected)names.remove(bad);
        }else warnings.add("无旧模型目录，只匹配本服已有模型");
        LegacyRules rules=LegacyRules.convert(LegacyRules.read(items),LegacyRules.read(pricing),names.keySet(),existing);
        rules.notes.addAll(warnings);
        if(!Files.isRegularFile(items))rules.notes.add("无 skin.yml");
        if(!Files.isRegularFile(pricing))rules.notes.add("无旧 shop.yml");
        Path entities=source.resolve("entityData");
        if(Files.isDirectory(entities))try(Stream<Path> list=Files.list(entities)){
            if(list.findAny().isPresent())rules.notes.add("检测到 entityData，未写入实体、方块或玩家存档");
        }
        // Record exact hashes for copied assets and the referenced models that will be reused.
        Set<String> refs=new LinkedHashSet<>(rules.lore.values());
        rules.entities.values().forEach(refs::addAll);refs.addAll(rules.prices.keySet());refs.addAll(copy.keySet());
        if(old!=null)for(String key:old.assets.keySet())if(names.containsKey(key)&&localNames.contains(key))refs.add(key);
        for(String key:refs)rules.required.put(key,names.get(key));
        return new Plan(rules,copy,same,conflicts);
    }

    private Plan scan()throws Exception{
        YamlConfiguration cfg=LegacyRules.read(data.resolve("migration.yml"));
        Path source=data.resolve(cfg.getString("directory","../DragonArmourers")).normalize();
        Path models=source.resolve(cfg.getString("models","skin-library")).normalize();
        String configured=LegacyRules.read(data.resolve("config.yml")).getString("library","skin-library");
        Path primary=configured.equals("skin-library")?data.resolve(configured):Paths.get(configured);
        if(primary.toAbsolutePath().normalize().startsWith(folder)||folder.startsWith(primary.toAbsolutePath().normalize()))
            throw new IOException("主库与迁移目录不能互相包含");
        if(folder.startsWith(models.toAbsolutePath().normalize()))throw new IOException("源目录不能包含迁移目录");
        Set<String> local=new HashSet<>();
        for(Map<?,?> row:LegacyRules.read(data.resolve("entities.yml")).getMapList("rules"))
            if(row.get("name") instanceof String)local.add(NpcRules.normalize((String)row.get("name")));
        Plan plan=plan(source,models,new ModelLibrary(primary),local);
        if(Files.exists(folder,LinkOption.NOFOLLOW_LINKS)&&!Files.isDirectory(folder,LinkOption.NOFOLLOW_LINKS))
            throw new IOException("迁移输出目录无效");
        Files.createDirectories(folder);
        atomic(folder.resolve("report.txt"),plan.report);
        return plan;
    }
    private static void atomic(Path file,String text)throws IOException{
        Path tmp=Files.createTempFile(file.getParent(),"tmp-",".txt");
        try{
            try(FileOutputStream stream=new FileOutputStream(tmp.toFile())){
                stream.write(text.getBytes(StandardCharsets.UTF_8));stream.getFD().sync();
            }
            Files.move(tmp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        }finally{Files.deleteIfExists(tmp);}
    }
    private String active()throws IOException{
        Path file=folder.resolve("active.txt");
        if(Files.notExists(file,LinkOption.NOFOLLOW_LINKS))return "off";
        if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)||Files.size(file)>32)throw new IOException("迁移选择无效");
        String id=new String(Files.readAllBytes(file),StandardCharsets.UTF_8).trim();
        if(!id.matches("[0-9a-f]{16}|off"))throw new IOException("迁移方案号无效");
        return id;
    }
    LegacyRules merge(ModelLibrary library)throws Exception{
        String id=active();
        if("off".equals(id))return new LegacyRules();
        Path root=folder.resolve(id);
        if(!Files.isDirectory(root,LinkOption.NOFOLLOW_LINKS))throw new IOException("找不到已选择的迁移方案");
        ModelLibrary archived=new ModelLibrary(root.resolve("models"));
        YamlConfiguration metadata=LegacyRules.read(root.resolve("converted.yml"));
        Map<String,String> expected=new HashMap<>();
        for(Map<?,?> item:metadata.getMapList("models"))expected.put((String)item.get("key"),(String)item.get("value"));
        library.errors.addAll(archived.errors);
        archived.assets.forEach((key,value)->{
            if(value.hash.equals(expected.get(key))&&!library.rejected.contains(key))library.assets.putIfAbsent(key,value);
            else library.errors.add("迁移模型未通过检查 "+key);
        });
        LegacyRules rules=LegacyRules.load(root.resolve("converted.yml"),library);
        library.errors.addAll(rules.notes);
        return rules;
    }
    private void select(String next,CommandSender sender)throws Exception{
        String old=active();
        Files.createDirectories(folder);
        atomic(folder.resolve("active.txt"),next);
        try{plugin.refresh();}
        catch(Exception failure){
            atomic(folder.resolve("active.txt"),old);
            try{plugin.refresh();}catch(Exception restore){failure.addSuppressed(restore);}
            throw failure;
        }
        sender.sendMessage("§a迁移选择已更新 "+next+"，原目录未变更。");
    }
    private void failed(CommandSender sender,Throwable error){
        plugin.getLogger().log(Level.WARNING,"迁移操作未完成",error);
        sender.sendMessage("§c迁移未完成，请查看服务端日志。");
    }
    void command(CommandSender sender,String[] args)throws Exception{
        if(working){sender.sendMessage("§e已有迁移任务运行中。");return;}
        if(args.length==2&&"off".equalsIgnoreCase(args[1])){select("off",sender);return;}
        boolean check=args.length==2&&"check".equalsIgnoreCase(args[1]);
        boolean apply=args.length==3&&"apply".equalsIgnoreCase(args[1])&&args[2].matches("[0-9a-f]{16}");
        if(!check&&!apply){sender.sendMessage("/fashion migrate check | apply <方案号> | off");return;}
        String token=apply?args[2]:"";
        working=true;
        sender.sendMessage("§7正在预检旧时装…");
        Bukkit.getScheduler().runTaskAsynchronously(plugin,()->{
            try{
                Plan plan=scan();
                if(apply && plan.id.equals(token))plan.stage(folder);
                Bukkit.getScheduler().runTask(plugin,()->{
                    try{
                        if(sender instanceof Player&&(!((Player)sender).isOnline()||!sender.hasPermission(Wardrobe.ADMIN)))return;
                        sender.sendMessage("§e"+plan.summary);
                        if(!apply||!token.equals(plan.id)){
                            if(apply)sender.sendMessage("§c方案号已变化，本次没有应用。");
                            sender.sendMessage("§7核对 legacy/report.txt 后执行 /fashion migrate apply "+plan.id);
                        }else select(plan.id,sender);
                    }catch(Exception e){failed(sender,e);}
                    finally{working=false;}
                });
            }catch(Exception e){Bukkit.getScheduler().runTask(plugin,()->{working=false;failed(sender,e);});}
        });
    }
}
