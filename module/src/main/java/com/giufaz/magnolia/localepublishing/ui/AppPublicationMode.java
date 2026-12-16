package com.giufaz.magnolia.localepublishing.ui;

import com.giufaz.magnolia.localepublishing.workflow.PublicationMode;
import com.giufaz.magnolia.localepublishing.workflow.PublicationModes;

import info.magnolia.objectfactory.ComponentProvider;
import info.magnolia.ui.api.app.AppContext;

/** How the app the dialog was opened in publishes: at once or through the approval workflow ({@link PublicationModes}). */
class AppPublicationMode {

    private final PublicationModes modes;
    private final ComponentProvider componentProvider;

    AppPublicationMode(PublicationModes modes, ComponentProvider componentProvider) {
        this.modes = modes;
        this.componentProvider = componentProvider;
    }

    /** @return DIRECT or WORKFLOW */
    PublicationMode current() {
        return modes.of(appName());
    }

    private String appName() {
        try {
            AppContext app = componentProvider.getComponent(AppContext.class);
            return app == null ? null : app.getName();
        } catch (RuntimeException e) {
            // a dialog opened outside an app: no app config applies
            return null;
        }
    }
}
