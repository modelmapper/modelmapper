package org.modelmapper.bugs;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertNull;

import java.util.Collections;
import java.util.List;
import org.modelmapper.Converter;
import org.modelmapper.ModelMapper;
import org.modelmapper.TypeMap;
import org.modelmapper.TypeToken;
import org.modelmapper.convention.MatchingStrategies;
import org.testng.annotations.Test;

@Test
public class GH714 {
  static class A {
    B b = new B();

    public String getA() { return "Source A"; }
    public B getB() { return b; }
  }

  static class B {
    C c = new C();

    public String getB() { return "Source B"; }
    public C getC() { return c; }
  }

  static class C {
    public String getC() { return "Source C"; }
  }

  static class ADto {
    String a;
    BDto b;

    public void setA(String a) { this.a = a; }
    public BDto getB() { return b; }
    public void setB(BDto b) { this.b = b; }
  }

  static class BDto {
    String b;
    CDto c;

    public void setB(String b) { this.b = b; }
    public CDto getC() { return c; }
    public void setC(CDto c) { this.c = c; }
  }

  static class CDto {
    String c;

    public void setC(String c) { this.c = c; }
  }

  private void registerConverter(ModelMapper mapper) {
    Converter<String, String> converter = ctx -> "Mapped C " + ctx.getSource();
    mapper.createTypeMap(C.class, CDto.class)
        .addMappings(m -> m.using(converter).map(C::getC, CDto::setC));
  }

  public void shouldApplyConverterRegisteredAfterParent() {
    ModelMapper mapper = new ModelMapper();
    mapper.getConfiguration().setMatchingStrategy(MatchingStrategies.STRICT)
        .setAmbiguityIgnored(true);
    Converter<String, String> converter = ctx -> "Mapped A " + ctx.getSource();
    mapper.createTypeMap(A.class, ADto.class)
        .addMappings(m -> m.using(converter).map(A::getA, ADto::setA));
    registerConverter(mapper);
    ADto result = mapper.map(new A(), ADto.class);
    assertEquals(result.a, "Mapped A Source A");
    assertEquals(result.b.b, "Source B");
    assertEquals(result.b.c.c, "Mapped C Source C");
  }

  public void shouldApplyConverterRegisteredBeforeParent() {
    ModelMapper mapper = new ModelMapper();
    registerConverter(mapper);
    mapper.createTypeMap(A.class, ADto.class);
    assertEquals(mapper.map(new A(), ADto.class).b.c.c, "Mapped C Source C");
  }

  public void shouldUseLateConverterAfterAnEarlierMapping() {
    ModelMapper mapper = new ModelMapper();
    TypeMap<B, BDto> parent = mapper.createTypeMap(B.class, BDto.class);
    assertEquals(parent.map(new B()).c.c, "Source C");
    registerConverter(mapper);
    assertEquals(parent.map(new B()).c.c, "Mapped C Source C");
  }

  public void shouldKeepExplicitParentMapping() {
    ModelMapper mapper = new ModelMapper();
    Converter<String, String> override = ctx -> "Parent " + ctx.getSource();
    mapper.createTypeMap(B.class, BDto.class).addMappings(m -> m.using(override)
        .map(b -> b.getC().getC(), (BDto d, String value) -> d.getC().setC(value)));
    registerConverter(mapper);
    assertEquals(mapper.map(new B(), BDto.class).c.c, "Parent Source C");
  }

  public void shouldKeepExplicitParentMappingWithoutConverter() {
    ModelMapper mapper = new ModelMapper();
    mapper.createTypeMap(B.class, BDto.class)
        .addMapping(b -> b.getC().getC(), (BDto d, String value) -> d.getC().setC(value));
    registerConverter(mapper);
    assertEquals(mapper.map(new B(), BDto.class).c.c, "Source C");
  }

  public void shouldIgnoreNamedChildTypeMap() {
    ModelMapper mapper = new ModelMapper();
    mapper.createTypeMap(B.class, BDto.class);
    Converter<String, String> converter = ctx -> "Named " + ctx.getSource();
    mapper.createTypeMap(C.class, CDto.class, "other")
        .addMappings(m -> m.using(converter).map(C::getC, CDto::setC));
    assertEquals(mapper.map(new B(), BDto.class).c.c, "Source C");
  }

  public void shouldPreserveTheNestedMappingCondition() {
    ModelMapper mapper = new ModelMapper();
    mapper.createTypeMap(B.class, BDto.class);
    Converter<String, String> converter = ctx -> "Mapped C " + ctx.getSource();
    mapper.createTypeMap(C.class, CDto.class)
        .addMappings(m -> m.when(ctx -> false).using(converter).map(C::getC, CDto::setC));
    BDto result = new BDto();
    result.c = new CDto();
    result.c.c = "Original";
    mapper.map(new B(), result);
    assertEquals(result.c.c, "Original");
  }

  public void shouldApplyConverterInsideTypedCollections() {
    ModelMapper mapper = new ModelMapper();
    mapper.createTypeMap(A.class, ADto.class);
    registerConverter(mapper);
    List<ADto> results = mapper.map(Collections.singletonList(new A()),
        new TypeToken<List<ADto>>() {}.getType());
    assertEquals(results.get(0).b.c.c, "Mapped C Source C");
  }

  public void shouldLeaveMissingChildNull() {
    ModelMapper mapper = new ModelMapper();
    mapper.createTypeMap(B.class, BDto.class);
    registerConverter(mapper);
    B source = new B();
    source.c = null;
    assertNull(mapper.map(source, BDto.class).c);
  }
}
