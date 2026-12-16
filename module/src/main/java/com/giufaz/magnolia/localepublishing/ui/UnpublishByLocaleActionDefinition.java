package com.giufaz.magnolia.localepublishing.ui;

import info.magnolia.ui.api.action.ActionType;
import info.magnolia.ui.dialog.actions.OpenDialogActionDefinition;

/**
 * Browser action "Unpublish by locale": opens the dialog {@value #DIALOG_ID}. Added by the module to the apps of its config;
 * by hand, by class or as {@code $type: unpublishByLocaleAction}, with an {@code availability}.
 */
@ActionType(UnpublishByLocaleActionDefinition.TYPE)
public class UnpublishByLocaleActionDefinition extends OpenDialogActionDefinition {

    public static final String TYPE = "unpublishByLocaleAction";
    public static final String DIALOG_ID = "publish-by-locale:unpublishByLocale";

    public UnpublishByLocaleActionDefinition() {
        setDialogId(DIALOG_ID);
        setPopulate(false);
        setLabel("publish-by-locale.actions.unpublishByLocale");
        setIcon("icon-unpublish");
    }
}
