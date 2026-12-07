package com.trustvault.common;

import java.util.Locale;

/** Emails are compared and stored lower-case, so "Bala@X.io" and "bala@x.io" are one account. */
public final class Emails {

    private Emails() {
    }

    public static String normalize(String email) {
        return email == null ? "" : email.strip().toLowerCase(Locale.ROOT);
    }
}
