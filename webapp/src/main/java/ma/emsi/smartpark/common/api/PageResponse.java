package ma.emsi.smartpark.common.api;

import java.util.List;

/** Liste paginée renvoyée par l'API : page commence à 0. */
public record PageResponse<T>(List<T> items, int page, int size, long total) {

    public static int safeSize(int size) {
        return size <= 0 ? 20 : Math.min(size, 100);
    }

    public static int safePage(int page) {
        return Math.max(page, 0);
    }
}
