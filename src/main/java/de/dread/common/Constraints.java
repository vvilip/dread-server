package de.dread.common;

import org.hibernate.exception.ConstraintViolationException;

public final class Constraints {

    private Constraints() {
    }

    public static boolean violated(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException) {
                return true;
            }
        }
        return false;
    }
}
