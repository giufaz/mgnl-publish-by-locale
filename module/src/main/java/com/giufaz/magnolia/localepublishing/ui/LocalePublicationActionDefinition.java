package com.giufaz.magnolia.localepublishing.ui;

import info.magnolia.ui.api.action.ConfiguredActionDefinition;

/** Confirm button of the "Publish by locale" / "Unpublish by locale" dialogs ({@code operation}). Referenced by class. */
public class LocalePublicationActionDefinition extends ConfiguredActionDefinition {

    private Operation operation = Operation.publish;

    public LocalePublicationActionDefinition() {
        setImplementationClass(LocalePublicationAction.class);
    }

    public Operation getOperation() {
        return operation;
    }

    public void setOperation(Operation operation) {
        this.operation = operation;
    }
}
