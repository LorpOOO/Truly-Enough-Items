package dev.lorp.tei.plugin.jei;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

final class JeiProxy {
   private static final Object[] NO_ARGS = new Object[0];
   private static final ClassValue<Constructor<?>> CTORS = new ClassValue<Constructor<?>>() {
      protected Constructor<?> computeValue(Class<?> type) {
         try {
            return Proxy.getProxyClass(type.getClassLoader(), type).getConstructor(InvocationHandler.class);
         } catch (NoSuchMethodException var3) {
            throw new IllegalStateException(var3);
         }
      }
   };

   private JeiProxy() {
   }

   static <T> T of(Class<T> iface, Map<String, JeiProxy.Handler> handlers) {
      InvocationHandler h = (proxy, method, args) -> {
         Object[] a = args == null ? NO_ARGS : args;
         if (method.isDefault()) {
            return InvocationHandler.invokeDefault(proxy, method, args);
         } else {
            JeiProxy.Handler handler = handlers.get(method.getName());
            if (handler != null) {
               return handler.call(proxy, a);
            } else {
               String var7 = method.getName();
               switch (var7) {
                  case "equals":
                     return proxy == a[0];
                  case "hashCode":
                     return System.identityHashCode(proxy);
                  case "toString":
                     return "TEI-JEI[" + iface.getSimpleName() + "]";
                  default:
                     return method.isDefault() ? InvocationHandler.invokeDefault(proxy, method, args) : fallback(method, proxy);
               }
            }
         }
      };

      try {
         return iface.cast(CTORS.get(iface).newInstance(h));
      } catch (ReflectiveOperationException var4) {
         return iface.cast(Proxy.newProxyInstance(iface.getClassLoader(), new Class[]{iface}, h));
      }
   }

   static <T> T empty(Class<T> iface) {
      return of(iface, Map.of());
   }

   static Map<String, JeiProxy.Handler> handlers() {
      return new HashMap<>();
   }

   private static Object fallback(Method m, Object proxy) {
      Class<?> r = m.getReturnType();
      if (r == void.class) {
         return null;
      } else if (r == boolean.class) {
         return false;
      } else if (r == int.class) {
         return 0;
      } else if (r == long.class) {
         return 0L;
      } else if (r == float.class) {
         return 0.0F;
      } else if (r == double.class) {
         return 0.0;
      } else if (r == short.class) {
         return (short)0;
      } else if (r == byte.class) {
         return (byte)0;
      } else if (r == char.class) {
         return '\u0000';
      } else if (r == String.class) {
         return "";
      } else if (r == Optional.class) {
         return Optional.empty();
      } else if (r == Stream.class) {
         return Stream.empty();
      } else if (r == List.class || r == Collection.class || r == Iterable.class) {
         return List.of();
      } else if (r == Set.class) {
         return Set.of();
      } else if (r == Map.class) {
         return Map.of();
      } else if (r == ItemStack.class) {
         return ItemStack.EMPTY;
      } else if (r == Component.class) {
         return Component.empty();
      } else if (r.isInstance(proxy)) {
         return proxy;
      } else {
         return r.isInterface() ? empty(r) : null;
      }
   }

   @FunctionalInterface
   interface Handler {
      Object call(Object var1, Object[] var2) throws Throwable;
   }
}
