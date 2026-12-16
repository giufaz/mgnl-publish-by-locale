package com.giufaz.magnolia.localepublishing.ui;

import info.magnolia.ui.api.action.ActionType;
import info.magnolia.ui.dialog.actions.OpenDialogActionDefinition;

/**
 * Browser action "Publish by locale": opens the dialog {@value #DIALOG_ID}. Added by the module to the apps of its config;
 * by hand, by class or as {@code $type: publishByLocaleAction}, with an {@code availability}.
 */
@ActionType(PublishByLocaleActionDefinition.TYPE)
public class PublishByLocaleActionDefinition extends OpenDialogActionDefinition {

    public static final String TYPE = "publishByLocaleAction";
    public static final String DIALOG_ID = "publish-by-locale:publishByLocale";

    public PublishByLocaleActionDefinition() {
        setDialogId(DIALOG_ID);
        setPopulate(false); // the dialog's field is not a property of the node
        setLabel("publish-by-locale.actions.publishByLocale");
        setIcon("icon-publish");
    }
}
