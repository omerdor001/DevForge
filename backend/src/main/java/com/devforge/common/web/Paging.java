package com.devforge.common.web;

/** Clamps client-supplied paging parameters instead of rejecting them. */
public final class Paging {

    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_SIZE = 50;

    private Paging() {
    }

    public static int page(int page) {
        return Math.max(0, page);
    }

    public static int size(int size) {
        return Math.clamp(size, 1, MAX_SIZE);
    }
}
