package sanpi.fashion;

import org.bukkit.Bukkit;
import org.bukkit.inventory.ItemStack;

import java.io.*;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;

/** The only wardrobe code that knows about 1.12 NMS. Bukkit YAML loses unknown item tags. */
final class WardrobeItemCodec implements WardrobeStore.Codec {
    private final EquipmentReader equipment;
    private final Constructor<?> compound, stack, readLimiter;
    private final Method asNms, asMirror, save, write, read;

    WardrobeItemCodec(EquipmentReader equipment) throws ReflectiveOperationException {
        this.equipment = equipment;
        String craftRoot = Bukkit.getServer().getClass().getPackage().getName();
        String nms = "net.minecraft.server." + craftRoot.substring(craftRoot.lastIndexOf('.') + 1) + ".";
        Class<?> craft = Class.forName(craftRoot + ".inventory.CraftItemStack");
        Class<?> tag = Class.forName(nms + "NBTTagCompound");
        Class<?> limiter = Class.forName(nms + "NBTReadLimiter");
        Class<?> io = Class.forName(nms + "NBTCompressedStreamTools");
        asNms = craft.getMethod("asNMSCopy", ItemStack.class);
        Class<?> item = asNms.getReturnType();
        asMirror = craft.getMethod("asCraftMirror", item);
        compound = tag.getConstructor();
        stack = item.getConstructor(tag);
        readLimiter = limiter.getConstructor(long.class);
        save = item.getMethod("save", tag);
        write = io.getMethod("a", tag, DataOutput.class);
        read = io.getMethod("a", DataInput.class, limiter);
    }

    @Override public String skin(ItemStack item) { return equipment.skin(item); }

    @Override public byte[] encode(ItemStack item) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            Object tag = save.invoke(asNms.invoke(null, item), compound.newInstance());
            write.invoke(null, tag, out);
        } catch (ReflectiveOperationException e) {
            throw new IOException("无法保存时装原始 NBT", e);
        }
        return bytes.toByteArray();
    }

    @Override public ItemStack decode(byte[] raw) throws IOException {
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(raw))) {
            Object tag = read.invoke(null, in, readLimiter.newInstance(4L * 1024 * 1024));
            if (in.read() != -1) throw new IOException("时装 NBT 含多余数据");
            return (ItemStack) asMirror.invoke(null, stack.newInstance(tag));
        } catch (ReflectiveOperationException e) {
            throw new IOException("无法还原时装原始 NBT", e);
        }
    }
}
