package org.modelmapper.bugs;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertTrue;

import java.lang.annotation.Annotation;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.reflect.Method;

import net.bytebuddy.ByteBuddy;
import net.bytebuddy.description.annotation.AnnotationDescription;
import net.bytebuddy.description.modifier.TypeManifestation;
import net.bytebuddy.description.modifier.Visibility;
import net.bytebuddy.implementation.StubMethod;
import org.modelmapper.ModelMapper;
import org.modelmapper.convention.MatchingStrategies;
import org.testng.annotations.Test;

@Test
public class GH501 {
  static class Request {
    public String getName() {
      return "item";
    }
  }

  static class Bean {
    private String metaClass;

    public String getMetaClass() {
      return metaClass;
    }

    public void setMetaClass(String metaClass) {
      this.metaClass = metaClass;
    }
  }

  private static Class<?> groovyDto() {
    // Reproduce Groovy's non-synthetic accessors without requiring Groovy on the classpath.
    ByteBuddy byteBuddy = new ByteBuddy();
    Class<? extends Annotation> internal = byteBuddy.makeAnnotation().name("groovy.transform.Internal")
        .annotateType(AnnotationDescription.Builder.ofType(Retention.class)
            .define("value", RetentionPolicy.RUNTIME).build())
        .make().load(null).getLoaded();
    Class<?> metaClass = byteBuddy.makeInterface().name("groovy.lang.MetaClass")
        .make().load(internal.getClassLoader()).getLoaded();
    AnnotationDescription marker = AnnotationDescription.Builder.ofType(internal).build();
    Class<?> base = byteBuddy.subclass(Object.class).name("example.BaseDto")
        .modifiers(Visibility.PUBLIC, TypeManifestation.ABSTRACT)
        .defineMethod("setMetaClass", void.class, Visibility.PUBLIC).withParameters(metaClass)
        .intercept(StubMethod.INSTANCE).annotateMethod(marker)
        .defineMethod("getMetaClass", metaClass, Visibility.PUBLIC)
        .intercept(StubMethod.INSTANCE).annotateMethod(marker)
        .make().load(metaClass.getClassLoader()).getLoaded();
    return byteBuddy.subclass(base).name("example.ItemDto")
        .defineMethod("setName", void.class, Visibility.PUBLIC).withParameters(String.class)
        .intercept(StubMethod.INSTANCE).make().load(base.getClassLoader()).getLoaded();
  }

  public void shouldIgnoreInheritedGroovyInfrastructure() {
    Class<?> item = groovyDto();
    ModelMapper mapper = new ModelMapper();
    mapper.getConfiguration().setMatchingStrategy(MatchingStrategies.STRICT);
    mapper.createTypeMap(Request.class, item).validate();
    assertTrue(mapper.createTypeMap(item, Bean.class).getMappings().isEmpty());
  }

  public void shouldAllowExplicitGroovyAccessors() throws Exception {
    Class<?> item = groovyDto();
    Method getter = item.getMethod("getMetaClass");
    Method setter = item.getMethod("setMetaClass", getter.getReturnType());
    ModelMapper mapper = new ModelMapper();
    mapper.createTypeMap(Request.class, item)
        .addMappings(mapping -> mapping.skip((dest, value) -> invoke(setter, dest, value)))
        .validate();
    mapper.emptyTypeMap(item, Bean.class)
        .addMapping(source -> invoke(getter, source), Bean::setMetaClass)
        .validate();
  }

  private static Object invoke(Method method, Object target, Object... args) {
    try {
      return method.invoke(target, args);
    } catch (ReflectiveOperationException e) {
      throw new AssertionError(e);
    }
  }

  public void shouldStillMapUserDefinedMetaClass() {
    Bean source = new Bean();
    source.setMetaClass("user property");
    Bean destination = new Bean();
    new ModelMapper().map(source, destination);
    assertEquals(destination.getMetaClass(), "user property");
  }
}
