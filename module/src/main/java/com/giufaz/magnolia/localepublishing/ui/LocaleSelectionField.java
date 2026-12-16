package com.giufaz.magnolia.localepublishing.ui;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.vaadin.shared.ui.ContentMode;
import com.vaadin.ui.CheckBoxGroup;
import com.vaadin.ui.Component;
import com.vaadin.ui.CustomField;
import com.vaadin.ui.Label;
import com.vaadin.ui.VerticalLayout;

/**
 * Checkboxes of the site's locales with their captions (the locked ones checked and fixed), and a text under them.
 */
class LocaleSelectionField extends CustomField<Set<String>> {

    static final String STYLE_LOCALES = "pbl-locales";
    static final String STYLE_INFO = "pbl-info";
    static final String STYLE_WARNING = "pbl-warning";

    private final List<String> codes;
    private final Map<String, String> captions;
    private final Set<String> locked;
    private final String infoHtml;
    private final boolean warning;

    private final CheckBoxGroup<String> group = new CheckBoxGroup<>();
    private Set<String> value;
    private boolean initialized;

    LocaleSelectionField(List<String> codes, Map<String, String> captions, Set<String> locked, String infoHtml, boolean warning) {
        this.codes = codes;
        this.captions = captions;
        this.locked = locked;
        this.infoHtml = infoHtml;
        this.warning = warning;
        this.value = new LinkedHashSet<>(locked);
    }

    @Override
    protected Component initContent() {
        group.setItems(codes);
        group.setItemCaptionGenerator(code -> captions.getOrDefault(code, code));
        group.setItemEnabledProvider(code -> !locked.contains(code));
        group.addStyleName(STYLE_LOCALES);
        group.setValue(value);
        group.addValueChangeListener(event -> {
            Set<String> picked = new LinkedHashSet<>(event.getValue());
            picked.addAll(locked);
            setValue(picked, event.isUserOriginated());
        });
        VerticalLayout layout = new VerticalLayout();
        layout.setMargin(false);
        layout.setSpacing(true);
        layout.addComponent(group);
        if (infoHtml != null && !infoHtml.isEmpty()) {
            Label info = new Label(infoHtml, ContentMode.HTML);
            info.addStyleName(STYLE_INFO);
            if (warning) {
                info.addStyleName(STYLE_WARNING);
            }
            info.setWidth(100, Unit.PERCENTAGE);
            layout.addComponent(info);
        }
        initialized = true;
        return layout;
    }

    @Override
    public Set<String> getValue() {
        return Collections.unmodifiableSet(new LinkedHashSet<>(value));
    }

    @Override
    protected void doSetValue(Set<String> newValue) {
        Set<String> picked = new LinkedHashSet<>();
        for (String code : codes) {
            if (newValue != null && newValue.contains(code) || locked.contains(code)) {
                picked.add(code);
            }
        }
        value = picked;
        if (initialized && !group.getValue().equals(picked)) {
            group.setValue(picked);
        }
    }
}
