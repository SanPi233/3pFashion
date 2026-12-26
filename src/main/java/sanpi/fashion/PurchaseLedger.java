package sanpi.fashion;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.file.*;
import java.util.*;
import java.util.zip.CRC32;

/**
 * One writer per server. PlayerPoints is external, so a process crash cannot be
 * made atomic with a points transfer. Persist the intent first and never replay it.
 */
final class PurchaseLedger {
    interface Points {
        int balance(UUID player) throws Exception;
        boolean take(UUID player,int amount) throws Exception;
    }
    enum Result { BOUGHT, OWNED, LOW, OFFLINE, DECLINED, PENDING, BUSY }
    static final class Order {
        final UUID number;
        final String skin;
        final int price,before;
        final long time;
        Order(UUID number,String skin,int price,int before,long time) {
            this.number=number;this.skin=skin;this.price=price;this.before=before;this.time=time;
        }
        String summary() {return number+" "+skin+"  "+price+" 点券，扣前 "+before+"，"+java.time.Instant.ofEpochMilli(time);}
    }
    static final class Account {
        final Map<String,Order> bought;
        final byte[] raw;
        Account(Map<String,Order> items,byte[] raw) {
            this.bought=Collections.unmodifiableMap(items);
            this.raw=raw;
        }
    }
    private static final int MAGIC=0x33504301, MAX_SIZE=8*1024*1024, LIMIT=50000;
    private final Path dir;
    private final Set<UUID> busy=new HashSet<>();
    private final Map<UUID,Account> cache=new HashMap<>();
    PurchaseLedger(Path dir) {this.dir=dir;}
    void forget(UUID id) {cache.remove(id);}
    void clear(){cache.clear();}
    boolean busy(){return !busy.isEmpty();}
    private Path data(UUID id){return dir.resolve(id+".dat");}
    private Path pending(UUID id){return dir.resolve(id+".pending");}
    boolean unresolved(UUID id){return !Files.notExists(pending(id),LinkOption.NOFOLLOW_LINKS);}
    Account account(UUID id) throws IOException {
        Account account=cache.get(id);
        if(account==null){account=read(id,data(id));cache.put(id,account);}
        return account;
    }
    Order review(UUID id)throws IOException {
        if(!unresolved(id))return null;
        return appended(read(id,data(id)),read(id,pending(id)));
    }

    Result buy(UUID id,String skin,int price,Points points) throws IOException {
        if(price<=0||skin==null||skin.trim().isEmpty()||skin.length()>512)throw new IllegalArgumentException("无效商品");
        if(!busy.add(id))return Result.BUSY;
        try {
            if(unresolved(id))return Result.PENDING;
            Account old=account(id);
            if(old.bought.containsKey(skin))return Result.OWNED;
            int balance;
            try{balance=points.balance(id);}catch(Exception|LinkageError error){return Result.OFFLINE;}
            if(balance<0)return Result.OFFLINE;
            if(balance<price)return Result.LOW;
            Account live=read(id,data(id));
            if(!Arrays.equals(old.raw,live.raw))throw new IOException("收藏已在外部变更，请重新登录");
            if(unresolved(id))return Result.PENDING;
            Map<String,Order> next=new LinkedHashMap<>(old.bought);
            Order order=new Order(UUID.randomUUID(),skin,price,balance,System.currentTimeMillis());
            next.put(skin,order);
            byte[] bytes=serialize(id,next);
            Files.createDirectories(dir);
            Path temp=Files.createTempFile(dir,id+"-",".tmp");
            try {
                try(FileOutputStream out=new FileOutputStream(temp.toFile())){
                    out.write(bytes);out.getFD().sync();
                }
                Files.move(temp,pending(id));
            } finally { Files.deleteIfExists(temp); }
            try {
                boolean paid=points.take(id,price);
                if(!paid) {
                    // A provider that changed the balance despite rejecting the call needs review.
                    if(points.balance(id)!=balance)return Result.PENDING;
                    archive(id,order,"declined");
                    return Result.DECLINED;
                }
                // A points listener may alter the debit. Never deliver or retry an ambiguous order.
                if (points.balance(id) != balance-price) return Result.PENDING;
                if(!Arrays.equals(old.raw,read(id,data(id)).raw) ||
                        !Arrays.equals(bytes,read(id,pending(id)).raw))return Result.PENDING;
                commit(id,new Account(next,bytes));
                return Result.BOUGHT;
            } catch(Exception|LinkageError ambiguous) {
                return Result.PENDING;
            }
        } finally {busy.remove(id);}
    }
    private void commit(UUID owner,Account account)throws IOException {
        Files.move(pending(owner),data(owner),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        cache.put(owner,account);
    }
    private void archive(UUID id,Order order,String reason)throws IOException {
        Path folder=Files.createDirectories(dir.resolve("history"));
        Files.move(pending(id),folder.resolve(id+"-"+order.number+"."+reason),StandardCopyOption.ATOMIC_MOVE);
    }
    /** A manual decision references the actual transaction number. Never calls the provider. */
    void resolve(UUID owner,UUID orderId,boolean paid)throws IOException {
        if(!busy.add(owner))throw new IOException("订单处理中");
        try {
            Account old=read(owner,data(owner)),candidate=read(owner,pending(owner));
            Order order=appended(old,candidate);
            if(!order.number.equals(orderId))throw new IOException("订单号不匹配");
            if(paid)commit(owner,candidate);
            else {archive(owner,order,"cancelled");cache.put(owner,old);}
        }finally{busy.remove(owner);}
    }
    private static Order appended(Account old,Account candidate)throws IOException{
        if(candidate.bought.size()!=old.bought.size()+1)throw new IOException("待核订单与现有收藏不一致");
        Iterator<Order> sequence=candidate.bought.values().iterator();
        for(Order a:old.bought.values()){
            Order b=sequence.next();
            if(!a.number.equals(b.number)||!a.skin.equals(b.skin)||a.price!=b.price||a.time!=b.time||a.before!=b.before)
                throw new IOException("待核订单基线不匹配");
        }
        return sequence.next();
    }
    private static byte[] serialize(UUID owner,Map<String,Order> orders)throws IOException{
        if(orders.size()>LIMIT)throw new IOException("收藏数量超限");
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try(DataOutputStream out=new DataOutputStream(bytes)){
            out.writeInt(MAGIC);out.writeLong(owner.getMostSignificantBits());out.writeLong(owner.getLeastSignificantBits());
            out.writeInt(orders.size());
            for(Order entry:orders.values()){
                out.writeLong(entry.number.getMostSignificantBits());out.writeLong(entry.number.getLeastSignificantBits());
                out.writeUTF(entry.skin);out.writeInt(entry.price);out.writeInt(entry.before);out.writeLong(entry.time);
                if(bytes.size()>MAX_SIZE-4)throw new IOException("收藏记录过大");
            }
            CRC32 crc=new CRC32();crc.update(bytes.toByteArray());out.writeInt((int)crc.getValue());
        }
        return bytes.toByteArray();
    }
    private static Account read(UUID id,Path path)throws IOException{
        Map<String,Order> orders=new LinkedHashMap<>();
        if(Files.notExists(path,LinkOption.NOFOLLOW_LINKS))return new Account(orders,null);
        if(!Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS)||Files.size(path)>MAX_SIZE)
            throw new IOException("收藏记录无法读取");
        byte[] raw=Files.readAllBytes(path);
        if(raw.length<28||raw.length>MAX_SIZE)throw new IOException("收藏记录长度异常");
        CRC32 crc=new CRC32();crc.update(raw,0,raw.length-4);
        if(ByteBuffer.wrap(raw).getInt(raw.length-4)!=(int)crc.getValue())throw new IOException("收藏记录校验失败");
        try(DataInputStream in=new DataInputStream(new ByteArrayInputStream(raw,0,raw.length-4))){
            if(in.readInt()!=MAGIC||!id.equals(new UUID(in.readLong(),in.readLong())))throw new IOException("收藏归属异常");
            int count=in.readInt();
            if(count<0||count>LIMIT)throw new IOException("收藏数量异常");
            for(int i=0;i<count;i++){
                Order item=new Order(new UUID(in.readLong(),in.readLong()),in.readUTF(),in.readInt(),in.readInt(),in.readLong());
                if(item.price<1||item.before<item.price||item.skin.trim().isEmpty()||item.skin.length()>512||
                        orders.put(item.skin,item)!=null)throw new IOException("收藏记录无效");
            }
            if(in.available()!=0)throw new IOException("收藏记录含多余字节");
        }
        return new Account(orders,raw);
    }
}
