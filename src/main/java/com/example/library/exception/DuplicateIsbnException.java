package com.example.library.exception;

import com.example.library.model.Book;
import org.hibernate.exception.ConstraintViolationException;

public class DuplicateIsbnException extends RuntimeException {

    public DuplicateIsbnException(String isbn) {
        super(messageFor(isbn));
    }

    public DuplicateIsbnException(String isbn, Throwable cause) {
        super(messageFor(isbn), cause);
    }

    /** Single source of the duplicate-ISBN wording, used by the service check and the DB fallback. */
    public static String messageFor(String isbn) {
        return "A book with ISBN " + isbn + " already exists";
    }

    /**
     * True if the cause chain contains a Hibernate constraint violation on the ISBN unique constraint.
     */
    public static boolean isIsbnUniqueViolation(Throwable ex) {
        for (Throwable t = ex; t != null; t = t.getCause()) {
            if (t instanceof ConstraintViolationException cve
                    && Book.ISBN_UNIQUE_CONSTRAINT.equalsIgnoreCase(normalize(cve.getConstraintName()))) {
                return true;
            }
            if (t.getCause() == t) {
                break;
            }
        }
        return false;
    }

    /**
     * Databases report the constraint name with extra decoration; H2 for example returns
     * "PUBLIC.UK_BOOKS_ISBN_INDEX_3" (schema prefix + backing-index suffix). Reduce it to the bare name.
     */
    private static String normalize(String constraintName) {
        if (constraintName == null) {
            return null;
        }
        String name = constraintName.substring(constraintName.lastIndexOf('.') + 1);
        return name.replaceFirst("(?i)_INDEX_\\d+$", "");
    }
}
