package sanpi.fashion;

import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;
import java.lang.reflect.Method;
import java.util.UUID;

/** No local currency and no fallback to running commands. Only PlayerPoints can debit. */
final class PlayerPointsBridge implements PurchaseLedger.Points {
    private Plugin provider;
    private Object api;
    private Method look,take;
    private void check()throws ReflectiveOperationException{
        Plugin found=Bukkit.getPluginManager().getPlugin("PlayerPoints");
        if(found==null||!found.isEnabled())throw new IllegalStateException("PlayerPoints 不可用");
        if(found==provider)return;
        Object instance=found.getClass().getMethod("getAPI").invoke(found);
        Method balance=instance.getClass().getMethod("look",UUID.class);
        Method debit=instance.getClass().getMethod("take",UUID.class,int.class);
        if((debit.getReturnType()!=boolean.class&&debit.getReturnType()!=Boolean.class) ||
                (balance.getReturnType()!=int.class&&balance.getReturnType()!=Integer.class))
            throw new NoSuchMethodException("PlayerPoints UUID API 返回值不兼容");
        provider=found;api=instance;look=balance;take=debit;
    }
    @Override public int balance(UUID id)throws Exception{
        check();
        return (Integer)look.invoke(api,id);
    }
    @Override public boolean take(UUID id,int price)throws Exception{
        if(price<1)throw new IllegalArgumentException("价格必须为正整数");
        check();
        return (Boolean)take.invoke(api,id,price);
    }
}
