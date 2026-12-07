package com.sourceadmin.gui.menus;

/** Cycles through enum values with null meaning "all". */
final class Cycle {

    private Cycle() {
    }

    static <E extends Enum<E>> E next(Class<E> type, E current) {
        E[] values = type.getEnumConstants();
        if (current == null) {
            return values[0];
        }
        int next = current.ordinal() + 1;
        return next >= values.length ? null : values[next];
    }
}
