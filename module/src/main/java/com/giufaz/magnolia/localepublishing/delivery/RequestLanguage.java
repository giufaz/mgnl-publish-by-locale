package com.giufaz.magnolia.localepublishing.delivery;

import java.util.Locale;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * The language a Delivery request asks for, with the rules of Magnolia's i18n filters: a {@code lang} other than {@code all},
 * or an {@code Accept-Language} that is not blank and not {@code *}, asks for the locale Magnolia negotiated.
 */
final class RequestLanguage {

    static final String LANG_PARAM = "lang";
    private static final String ALL = "all";

    private RequestLanguage() {
    }

    /** Empty for {@code lang=all} (the raw values of every locale) and for a request without a preference (the default). */
    static Optional<Locale> of(String langParam, String acceptLanguage, Supplier<Locale> negotiated) {
        if (langParam != null && !langParam.isBlank()) {
            return ALL.equalsIgnoreCase(langParam.trim()) ? Optional.empty() : Optional.ofNullable(negotiated.get());
        }
        boolean explicit = acceptLanguage != null && !acceptLanguage.isBlank() && !"*".equals(acceptLanguage.trim());
        return explicit ? Optional.ofNullable(negotiated.get()) : Optional.empty();
    }
}
