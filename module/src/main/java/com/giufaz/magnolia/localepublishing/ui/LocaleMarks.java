package com.giufaz.magnolia.localepublishing.ui;

import java.util.Map;
import java.util.function.Function;

import com.giufaz.magnolia.localepublishing.model.ActivationStatus;

/**
 * HTML of the column: one small mark per locale in the colours of Magnolia's status column, wrapped and cut after two lines
 * (sizes set here: a module cannot add rules to the AdminCentral theme).
 */
final class LocaleMarks {

    // Two lines of marks (2 x 16 px) and the gap between them: what is left over is not shown
    private static final String BOX_STYLE = "display:inline-block;max-height:34px;overflow:hidden;vertical-align:middle;line-height:14px";
    // The marks, as high as they need: the "…" mark measures itself against this height
    private static final String FLOW_STYLE = "display:inline-flex;flex-wrap:wrap;gap:2px 3px;position:relative;white-space:normal;"
            + "vertical-align:top;line-height:14px";
    // At the right end of the second line. A percentage in max-height is taken from the height of the marks: 34 px or
    // less gives 0 (not shown), a third line (52 px) gives the full height
    static final String MORE_STYLE = "position:absolute;right:0;top:18px;height:16px;max-height:calc((100% - 35px) * 999);"
            + "overflow:hidden;box-sizing:border-box;border-radius:4px;padding:0 4px;font-size:15px;line-height:10px;font-weight:700;letter-spacing:1px;"
            + "background:#fff;color:#333;box-shadow:inset 0 0 0 1px #999,-3px 0 0 #fff";
    private static final String MARK_STYLE = "border-radius:4px;padding:0 5px;font-size:11px;line-height:14px;font-weight:400;"
            + "white-space:nowrap";

    private LocaleMarks() {
    }

    /** @param states state per locale code, in the order to show */
    static String html(Map<String, ActivationStatus> states) {
        StringBuilder html = new StringBuilder("<span class=\"pbl-marks\" style=\"").append(BOX_STYLE).append("\">")
                .append("<span class=\"pbl-flow\" style=\"").append(FLOW_STYLE).append("\">");
        states.forEach((locale, state) -> html.append("<span class=\"pbl-mark pbl-").append(cssName(state)).append(' ')
                .append(colorClass(state)).append("\" style=\"").append(MARK_STYLE).append("\">").append(escape(locale))
                .append("</span>"));
        return html.append("<span class=\"pbl-more\" style=\"").append(MORE_STYLE).append("\">…</span></span></span>").toString();
    }

    // as in the stamp's JSON: published, modified, notPublished
    private static String cssName(ActivationStatus state) {
        return switch (state) {
            case PUBLISHED -> "published";
            case MODIFIED -> "modified";
            case NOT_PUBLISHED -> "notPublished";
        };
    }

    /** One line per language: "French (fr) — modified". */
    static String tooltip(Map<String, ActivationStatus> states, Function<String, String> languageName, Function<ActivationStatus, String> stateName) {
        StringBuilder html = new StringBuilder();
        states.forEach((locale, state) -> html.append("<div class=\"pbl-tip\" style=\"text-align:left\">").append(escape(languageName.apply(locale)))
                .append(" — ").append(escape(stateName.apply(state))).append("</div>"));
        return html.toString();
    }

    // As Magnolia shows the three states of a node: green, yellow, red ("Draft" = not published)
    private static String colorClass(ActivationStatus state) {
        return switch (state) {
            case PUBLISHED -> "color-status-published";
            case MODIFIED -> "color-status-modified";
            case NOT_PUBLISHED -> "color-status-draft";
        };
    }

    static String escape(String text) {
        if (text == null) {
            return "";
        }
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
