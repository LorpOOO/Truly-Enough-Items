package dev.lorp.tei.lootview.plugin.mods;

import com.google.common.collect.Lists;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class ReflectionUtils {
   public static <T extends BaseAccessor<?>> T copyClassData(Class<T> myClass, Object targetObject) {
      try {
         ClassAccessor classAnnotation = myClass.getAnnotation(ClassAccessor.class);
         if (classAnnotation != null) {
            Class<?> targetClass = Class.forName(classAnnotation.value());
            T myObject = (T)createObject(myClass, targetObject);

            for (Field myField : myClass.getDeclaredFields()) {
               FieldAccessor fieldAnnotation = myField.getAnnotation(FieldAccessor.class);
               if (fieldAnnotation != null) {
                  Optional<Field> optional = getFieldsUpTo(targetClass, Object.class).stream().filter(f -> f.getName().equals(myField.getName())).findFirst();
                  if (!optional.isPresent()) {
                     throw new NoSuchFieldException(myField.getName());
                  }

                  Field targetField = optional.get();
                  targetField.setAccessible(true);
                  myField.setAccessible(true);
                  Object value = targetField.get(targetObject);
                  if (fieldAnnotation.clazz() == Object.class) {
                     myField.set(myObject, value);
                  } else {
                     myField.set(myObject, copyClassData((Class)fieldAnnotation.clazz(), value));
                  }
               }
            }

            return myObject;
         } else {
            throw new IllegalStateException("Class is not annotated with @ClassAccessor");
         }
      } catch (Throwable var13) {
         throw new IllegalStateException(var13);
      }
   }

   private static <T> T createObject(Class<T> myClass, Object object) {
      return Arrays.stream(myClass.getConstructors())
         .filter(c -> c.getParameterCount() == 1 && c.getParameterTypes()[0].isAssignableFrom(object.getClass()))
         .findFirst()
         .map(c -> {
            c.setAccessible(true);

            try {
               return (T)c.newInstance(object);
            } catch (IllegalAccessException | InvocationTargetException | InstantiationException var3) {
               throw new RuntimeException(var3);
            }
         })
         .orElseGet(() -> {
            Constructor<T> declaredConstructor;
            try {
               declaredConstructor = myClass.getDeclaredConstructor();
            } catch (NoSuchMethodException var4) {
               throw new RuntimeException(var4);
            }

            declaredConstructor.setAccessible(true);

            try {
               return declaredConstructor.newInstance();
            } catch (IllegalAccessException | InvocationTargetException | InstantiationException var3) {
               throw new RuntimeException(var3);
            }
         });
   }

   @NotNull
   private static List<Field> getFieldsUpTo(Class<?> startClass, @Nullable Class<?> exclusiveParent) {
      List<Field> currentClassFields = Lists.newArrayList(startClass.getDeclaredFields());
      Class<?> parentClass = startClass.getSuperclass();
      if (parentClass != null && !parentClass.equals(exclusiveParent)) {
         List<Field> parentClassFields = getFieldsUpTo(parentClass, exclusiveParent);
         currentClassFields.addAll(parentClassFields);
      }

      return currentClassFields;
   }
}
