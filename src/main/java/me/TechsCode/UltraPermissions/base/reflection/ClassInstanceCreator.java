package me.TechsCode.UltraPermissions.base.reflection;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.function.Supplier;

public class ClassInstanceCreator {
   // ClassValue avoids retaining an add-on class loader after that add-on is unloaded.
   private static final ClassValue<Supplier<?>> FACTORIES = new ClassValue<>() {
      @Override
      protected Supplier<?> computeValue(Class<?> type) {
         try {
            Constructor<?> constructor = type.getDeclaredConstructor();
            if (!constructor.trySetAccessible()) throw new IllegalStateException("Inaccessible storage constructor: " + type.getName());
            return () -> {
               try {
                  return constructor.newInstance();
               } catch (ReflectiveOperationException failure) {
                  throw new IllegalStateException("Cannot construct " + type.getName(), failure);
               }
            };
         } catch (NoSuchMethodException missing) {
            return legacyFactory(type);
         }
      }
   };

   public static <T> T create(Class<T> type) {
      return type.cast(FACTORIES.get(type).get());
   }

   // Old third-party storables can lack a no-arg constructor. Resolve this optional
   // fallback only for those classes. Every built-in model uses an ordinary constructor.
   private static Supplier<?> legacyFactory(Class<?> type) {
      try {
         Class<?> unsafe = Class.forName("sun.misc.Unsafe");
         Field field = unsafe.getDeclaredField("theUnsafe");
         field.setAccessible(true);
         Object allocator = field.get(null);
         Method allocate = unsafe.getMethod("allocateInstance", Class.class);
         return () -> {
            try {
               return allocate.invoke(allocator, type);
            } catch (ReflectiveOperationException failure) {
               throw new IllegalStateException("Cannot allocate legacy storable " + type.getName(), failure);
            }
         };
      } catch (ReflectiveOperationException failure) {
         throw new IllegalStateException("Provide a no-argument constructor for " + type.getName(), failure);
      }
   }
}
