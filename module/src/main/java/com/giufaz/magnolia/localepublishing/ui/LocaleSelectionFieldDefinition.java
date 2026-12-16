package com.giufaz.magnolia.localepublishing.ui;

import java.util.Set;

import info.magnolia.ui.field.ConfiguredFieldDefinition;

/**
 * Field of the two dialogs: one checkbox per locale of the node's site, with its status; its value is the set of picked locale codes.
 */
public class LocaleSelectionFieldDefinition extends ConfiguredFieldDefinition<Set<String>> {

    private Operation operation = Operation.publish;

    @SuppressWarnings({ "unchecked", "rawtypes" })
    public LocaleSelectionFieldDefinition() {
        setType(Set.class);
        setFactoryClass((Class) LocaleSelectionFieldFactory.class);
    }

    public Operation getOperation() {
        return operation;
    }

    public void setOperation(Operation operation) {
        this.operation = operation;
    }
}
