package com.example.demo.notifications.domain;

import com.example.demo.common.events.RequestWorkflowEvent.Kind;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/** Store event names as text: adding an event must not require extending a database ENUM. */
@Converter
public class WorkflowKindConverter implements AttributeConverter<Kind,String> {
    @Override public String convertToDatabaseColumn(Kind kind){return kind==null?null:kind.name();}
    @Override public Kind convertToEntityAttribute(String value){return value==null?null:Kind.valueOf(value);}
}
