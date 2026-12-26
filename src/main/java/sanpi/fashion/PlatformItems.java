package sanpi.fashion;

import org.bukkit.Bukkit;
import org.bukkit.inventory.ItemStack;
import java.io.*;
import java.lang.reflect.*;
import java.util.*;

/** Narrow bridge to Minecraft's original "skin" string. Since 1.20.5 it lives in custom_data. */
final class PlatformItems {
    private final Method toNms, fromNms, tagReader, tagWriter, value, put, remove, has, copy;
    private final Object component;
    private final Constructor<?> constructor;
    private final boolean modern;

    PlatformItems() throws ReflectiveOperationException {
        String root = Bukkit.getServer().getClass().getPackage().getName();
        Class<?> craft = Class.forName(root + ".inventory.CraftItemStack");
        toNms = craft.getMethod("asNMSCopy", ItemStack.class);
        Class<?> nms = toNms.getReturnType();
        modern = !root.endsWith(".v1_12_R1");
        fromNms = Arrays.stream(craft.getMethods()).filter(m -> m.getName().equals("asBukkitCopy")
            && Modifier.isStatic(m.getModifiers()) && m.getParameterCount()==1
            && m.getParameterTypes()[0].isAssignableFrom(nms)).findFirst()
            .orElseThrow(() -> new NoSuchMethodException("CraftItemStack.asBukkitCopy"));
        Class<?> tag;
        if (present("net.minecraft.core.component.DataComponents")) {
            Class<?> type = Class.forName("net.minecraft.core.component.DataComponentType");
            Class<?> custom = Class.forName("net.minecraft.world.item.component.CustomData");
            tag = Class.forName("net.minecraft.nbt.CompoundTag");
            component = Class.forName("net.minecraft.core.component.DataComponents").getField("CUSTOM_DATA").get(null);
            tagReader = nms.getMethod("get", type);
            tagWriter = custom.getMethod("set", type, nms, tag);
            copy = custom.getMethod("copyTag");
            value = tag.getMethod("getString", String.class);
            put = tag.getMethod("putString", String.class, String.class);
            remove = tag.getMethod("remove", String.class);
            has = null;
        } else {
            component = null;
            copy = null;
            tagReader = lookup(nms, new String[]{"getTag","v"});
            tag = tagReader.getReturnType();
            tagWriter = lookup(nms, new String[]{"setTag","c"}, tag);
            value = lookup(tag, new String[]{"getString","l"}, String.class);
            put = lookup(tag, new String[]{"setString","putString","a"}, String.class, String.class);
            remove = lookup(tag, new String[]{"remove","r"}, String.class);
            has = lookup(tag, new String[]{"hasKeyOfType","contains","b"}, String.class, int.class);
        }
        constructor = tag.getConstructor();
    }

    boolean modern() { return modern; }

    private static boolean present(String name) {
        try { Class.forName(name); return true; } catch (ClassNotFoundException ignored) { return false; }
    }
    private static Method lookup(Class<?> type, String[] names, Class<?>... args) throws NoSuchMethodException {
        for (String name : names) {
            try { return type.getMethod(name, args); } catch (NoSuchMethodException ignored) { }
        }
        throw new NoSuchMethodException(type.getName()+" "+Arrays.toString(names));
    }

    private Object tag(Object stack) throws ReflectiveOperationException {
        if (component == null) return tagReader.invoke(stack);
        Object data = tagReader.invoke(stack, component);
        return data == null ? null : copy.invoke(data);
    }

    String read(ItemStack stack) {
        try {
            Object tag = tag(toNms.invoke(null, stack));
            if (tag == null || (has != null && !Boolean.TRUE.equals(has.invoke(tag, "skin", 8)))) return null;
            Object raw = value.invoke(tag, "skin");
            if (raw instanceof Optional) raw = ((Optional<?>) raw).orElse(null);
            return raw instanceof String && !((String)raw).isEmpty() ? (String)raw : null;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("读取物品 skin 失败", e);
        }
    }

    ItemStack write(ItemStack original, String skin) throws ReflectiveOperationException {
        Object nms = toNms.invoke(null, original);
        Object tag = tag(nms);
        if (tag == null) tag = constructor.newInstance();
        if (skin == null) remove.invoke(tag, "skin"); else put.invoke(tag, "skin", skin);
        if (component == null) tagWriter.invoke(nms, tag);
        else tagWriter.invoke(null, component, nms, tag);
        return (ItemStack)fromNms.invoke(null, nms);
    }

    /** Paper's item serializer retains components, custom NBT and the Minecraft data version. */
    static final class PaperCodec implements WardrobeStore.Codec {
        private static final int MAGIC=0x33505001;
        private final EquipmentReader equipment;
        private final Method save,load;
        PaperCodec(EquipmentReader equipment) throws NoSuchMethodException {
            this.equipment=equipment;
            save=ItemStack.class.getMethod("serializeAsBytes");
            load=ItemStack.class.getMethod("deserializeBytes",byte[].class);
        }
        @Override public byte[] encode(ItemStack stack) throws IOException {
            try {
                byte[] raw=(byte[])save.invoke(stack);
                ByteArrayOutputStream out=new ByteArrayOutputStream(raw.length+4);
                new DataOutputStream(out).writeInt(MAGIC);
                out.write(raw);
                return out.toByteArray();
            } catch(ReflectiveOperationException e){throw new IOException("Paper 物品保存失败",e);}
        }
        @Override public ItemStack decode(byte[] raw) throws IOException {
            if(raw.length < 5 || new DataInputStream(new ByteArrayInputStream(raw)).readInt()!=MAGIC)
                throw new IOException("物品来自不同服务端格式，请在原版本取回再迁移");
            try{return (ItemStack)load.invoke(null,(Object)Arrays.copyOfRange(raw,4,raw.length));}
            catch(ReflectiveOperationException e){throw new IOException("Paper 物品读取失败",e);}
        }
        @Override public String skin(ItemStack item){return equipment.skin(item);}
    }
}
