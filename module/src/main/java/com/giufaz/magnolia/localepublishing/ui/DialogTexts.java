package com.giufaz.magnolia.localepublishing.ui;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import com.giufaz.magnolia.localepublishing.publication.NodeStatusService.NodeStatus;
import com.giufaz.magnolia.localepublishing.publication.NodeInspector.BaseKind;
import com.giufaz.magnolia.localepublishing.model.ActivationStatus;

import com.giufaz.magnolia.localepublishing.workflow.ApprovalWorkflow;

import info.magnolia.i18nsystem.SimpleTranslator;

/**
 * Texts of the two dialogs: the caption of each locale and the messages around it. Editors read "not published", never "hidden".
 */
class DialogTexts {

    private static final String PREFIX = "publish-by-locale.dialog.";

    private final SimpleTranslator i18n;
    private final Locale userLocale;

    DialogTexts(SimpleTranslator i18n, Locale userLocale) {
        this.i18n = i18n;
        this.userLocale = userLocale;
    }

    /** "French (fr)". */
    String language(String code) {
        Locale locale = Locale.forLanguageTag(code.replace('_', '-'));
        String name = locale.getDisplayName(userLocale);
        return (name.isEmpty() ? code : name) + " (" + code + ")";
    }

    String languages(Collection<String> codes) {
        return codes.stream().map(this::language).collect(Collectors.joining(", "));
    }

    /** Caption of every language: name, state and the notes that belong to it, in the site's order (default first). */
    Map<String, String> captions(NodeStatus status, Operation operation, Set<String> locked) {
        Map<String, String> captions = new LinkedHashMap<>();
        status.statuses().forEach((code, activationStatus) -> {
            List<String> parts = new ArrayList<>();
            parts.add(state(activationStatus));
            boolean isDefault = code.equals(status.defaultLocale());
            if (isDefault) {
                parts.add(t("default"));
            }
            if (operation == Operation.publish) {
                if (isDefault && locked.contains(code)) {
                    parts.add(t(status.base() == BaseKind.NONE ? "requiredFirst" : "requiredMoved"));
                } else if (activationStatus == ActivationStatus.NOT_PUBLISHED && !isDefault) {
                    parts.add(t("makesVisible"));
                }
            } else if (locked.contains(code)) {
                parts.add(t("notPublishedYet"));
            }
            captions.put(code, language(code) + " — " + String.join(" · ", parts));
        });
        return captions;
    }

    /** The warning under the languages of "Unpublish by locale", with Magnolia's warning icon. */
    String unpublishWarning() {
        return "<p><span class=\"icon-warning\" style=\"margin-right: 6px\"></span>" + escape(t("defaultUnpublishWarning")) + "</p>";
    }

    /** Shown in place of the languages of "Unpublish by locale" when the node was moved or renamed since its last publication. */
    String unpublishMoved() {
        return paragraph(t("unpublishMoved"));
    }

    /**
     * Shown in place of the languages while a request waits for approval on the node: two paragraphs, messages
     * {@code waiting.pending} (who and when, if known) and {@code waiting.oneAtATime}.
     */
    String waiting(ApprovalWorkflow.Waiting waiting) {
        String pending = waiting.requestor() != null && waiting.since() != null
                ? t("waiting.pending", waiting.requestor(), new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm").format(waiting.since()))
                : t("waiting.pendingNoDetails");
        return "<p><span class=\"icon-warning\" style=\"margin-right: 6px\"></span>" + escape(pending) + "</p><p>"
                + escape(t("waiting.oneAtATime")) + "</p>";
    }

    /** Shown in place of the languages when their state cannot be read. */
    String unavailable() {
        return paragraph(t("unavailable"));
    }

    String state(ActivationStatus status) {
        return t("state." + status.name());
    }

    String t(String key, Object... args) {
        return i18n.translate(PREFIX + key, args);
    }

    private static String paragraph(String text) {
        return "<p>" + escape(text) + "</p>";
    }

    private static String escape(String text) {
        if (text == null) {
            return "";
        }
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
