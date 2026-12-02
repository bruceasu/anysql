package com.asql.core;

import java.util.Set;

/**
 * Definition of property that may be specified for asql.
 *
 * @see BuiltInProperty
 */
public interface AsqlProperty {
    String DEFAULT = "default";
    String[] BOOLEAN_VALUES = {
            Boolean.TRUE.toString(),
            Boolean.FALSE.toString()
    };

    String propertyName();

    Object defaultValue();

    boolean isReadOnly();

    boolean couldBeStored();

    Type type();

    Set<String> getAvailableValues();

    /**
     * Property writer.
     */
    @FunctionalInterface
    interface Writer {
        void write(String value);
    }

    /**
     * Data type of property.
     */
    enum Type {
        BOOLEAN,
        CHAR,
        FILE_PATH,
        INTEGER,
        STRING;
    }

}

// End SqlLineProperty.java