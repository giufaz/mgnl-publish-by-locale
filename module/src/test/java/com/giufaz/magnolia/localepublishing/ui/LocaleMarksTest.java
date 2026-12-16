package com.giufaz.magnolia.localepublishing.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.giufaz.magnolia.localepublishing.model.ActivationStatus;

/** The HTML of the status column per language. */
class LocaleMarksTest {

    private static Map<String, ActivationStatus> states() {
        Map<String, ActivationStatus> states = new LinkedHashMap<>();
        states.put("en", ActivationStatus.PUBLISHED);
        states.put("de_CH", ActivationStatus.MODIFIED);
        states.put("it", ActivationStatus.NOT_PUBLISHED);
        return states;
    }

    @Test
    void test_html_oneMarkPerLanguage_inOrderWithMagnoliasColours() {
        String html = LocaleMarks.html(states());
        int en = html.indexOf("color-status-published");
        int deCh = html.indexOf("color-status-modified");
        int it = html.indexOf("color-status-draft");
        assertTrue(en > 0 && en < deCh && deCh < it, html);
        assertTrue(html.contains("pbl-mark pbl-published color-status-published\""), html);
        assertTrue(html.contains(">en</span>") && html.contains(">de_CH</span>") && html.contains(">it</span>"), html);
        // the marks wrap, and what is below the second line is cut
        assertTrue(html.contains("flex-wrap:wrap") && html.contains("max-height:34px") && html.contains("overflow:hidden"), html);
    }

    @Test
    void test_html_cutLanguagesMark_comesLastSizedByTheStyle() {
        String html = LocaleMarks.html(states());
        assertTrue(html.endsWith("<span class=\"pbl-more\" style=\"" + LocaleMarks.MORE_STYLE + "\">…</span></span></span>"), html);
        // not shown while the marks take two lines (34 px) or less
        assertTrue(LocaleMarks.MORE_STYLE.contains("max-height:calc((100% - 35px) * 999)"));
        assertEquals(3, html.split("pbl-mark ", -1).length - 1, html);
    }

    @Test
    void test_tooltip_everyLanguage_withItsNameAndState() {
        String tip = LocaleMarks.tooltip(states(), code -> "Name of " + code, state -> state.name().toLowerCase().replace('_', ' '));
        String line = "<div class=\"pbl-tip\" style=\"text-align:left\">";
        assertEquals(line + "Name of en — published</div>" + line + "Name of de_CH — modified</div>" + line + "Name of it — not published</div>",
                tip);
    }

    @Test
    void test_html_texts_areEscaped() {
        Map<String, ActivationStatus> states = new LinkedHashMap<>();
        states.put("<b>", ActivationStatus.PUBLISHED);
        assertFalse(LocaleMarks.html(states).contains("<b>"));
        assertTrue(LocaleMarks.html(states).contains("&lt;b&gt;"));
        assertFalse(LocaleMarks.tooltip(states, code -> code, state -> "<i>").contains("<i>"));
    }
}
