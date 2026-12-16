package com.giufaz.magnolia.localepublishing.ui;

import info.magnolia.ui.field.ConfiguredFieldDefinition;

/**
 * Field of the two dialogs: the comment for the approver, shown only where the app publishes through the approval workflow.
 */
public class RequestCommentFieldDefinition extends ConfiguredFieldDefinition<String> {

    @SuppressWarnings({ "unchecked", "rawtypes" })
    public RequestCommentFieldDefinition() {
        setType(String.class);
        setFactoryClass((Class) RequestCommentFieldFactory.class);
    }
}
