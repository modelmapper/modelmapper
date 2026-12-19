/*
 * Copyright 2011 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.modelmapper.internal.converter;

import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Map.Entry;
import java.util.SortedMap;
import java.util.TreeMap;

import net.jodah.typetools.TypeResolver;

import org.modelmapper.internal.util.MappingContextHelper;
import org.modelmapper.spi.ConditionalConverter;
import org.modelmapper.spi.Mapping;
import org.modelmapper.spi.MappingContext;
import org.modelmapper.spi.PropertyMapping;

/**
 * Converts {@link Map} instances to each other.
 *
 * @author Jonathan Halterman
 */
class MapConverter implements ConditionalConverter<Map<?, ?>, Map<Object, Object>> {
  public Map<Object, Object> convert(MappingContext<Map<?, ?>, Map<Object, Object>> context) {
    Map<?, ?> source = context.getSource();
    if (source == null)
      return null;

    Map<Object, Object> destination = context.getDestination() == null ? createDestination(context)
        : context.getDestination();
    Mapping mapping = context.getMapping();

    Type keyElementType = Object.class;
    Type valueElementType = Object.class;
    Type mapType = mapping instanceof PropertyMapping && !MappingContextHelper.isMapEntry(context)
        ? mapping.getLastDestinationProperty().getGenericType() : context.getGenericDestinationType();
    if (mapType instanceof ParameterizedType) {
      Type[] elementTypes = ((ParameterizedType) mapType).getActualTypeArguments();
      if (elementTypes.length == 2) {
        keyElementType = elementType(elementTypes[0], context);
        valueElementType = elementType(elementTypes[1], context);
      }
    }

    for (Entry<?, ?> entry : source.entrySet()) {
      Object key = null;
      if (entry.getKey() != null) {
        MappingContext<?, ?> keyContext = context.create(entry.getKey(), keyElementType);
        key = context.getMappingEngine().map(keyContext);
      }

      Object value = null;
      if (entry.getValue() != null) {
        MappingContext<?, ?> valueContext = context.create(entry.getValue(), valueElementType);
        value = context.getMappingEngine().map(valueContext);
      }

      destination.put(key, value);
    }

    return destination;
  }

  private Type elementType(Type type, MappingContext<?, ?> context) {
    Mapping mapping = context.getMapping();
    if (!(mapping instanceof PropertyMapping))
      return type;
    Class<?> owner = MappingContextHelper.isMapEntry(context)
        ? mapping.getLastDestinationProperty().getInitialType() : Map.class;
    Class<?> raw = TypeResolver.resolveRawClass(type, owner);
    if (type instanceof ParameterizedType
        && (Collection.class.isAssignableFrom(raw) || Map.class.isAssignableFrom(raw)))
      return type;
    return raw == TypeResolver.Unknown.class ? Object.class : raw;
  }

  public MatchResult match(Class<?> sourceType, Class<?> destinationType) {
    return Map.class.isAssignableFrom(sourceType) && Map.class.isAssignableFrom(destinationType) ? MatchResult.FULL
        : MatchResult.NONE;
  }

  protected Map<Object, Object> createDestination(
      MappingContext<Map<?, ?>, Map<Object, Object>> context) {
    if (!context.getDestinationType().isInterface())
      return context.getMappingEngine().createDestination(context);
    if (SortedMap.class.isAssignableFrom(context.getDestinationType()))
      return new TreeMap<Object, Object>();
    return new HashMap<Object, Object>();
  }
}
