package org.modelmapper.bugs;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertTrue;

import java.lang.annotation.Annotation;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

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

  public void shouldIgnoreInheritedGroovyInfrastructure() {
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
    Class<?> item = byteBuddy.subclass(base).name("example.ItemDto")
        .defineMethod("setName", void.class, Visibility.PUBLIC).withParameters(String.class)
        .intercept(StubMethod.INSTANCE).make().load(base.getClassLoader()).getLoaded();

    ModelMapper mapper = new ModelMapper();
    mapper.getConfiguration().setMatchingStrategy(MatchingStrategies.STRICT);
    mapper.createTypeMap(Request.class, item).validate();
    assertTrue(mapper.createTypeMap(item, Bean.class).getMappings().isEmpty());
  }

  public void shouldStillMapUserDefinedMetaClass() {
    Bean source = new Bean();
    source.setMetaClass("user property");
    Bean destination = new Bean();
    new ModelMapper().map(source, destination);
    assertEquals(destination.getMetaClass(), "user property");
  }
}
