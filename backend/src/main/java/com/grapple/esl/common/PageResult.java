package com.grapple.esl.common;

import java.util.List;

public record PageResult<T>(List<T> items, long total, int page, int size) {
    public static long offset(int page, int size) {
        if (page < 0 || size < 1 || size > 200)
            throw ApiException.badRequest(
                    "Page must be non-negative and size must be between 1 and 200.");
        return (long) page * size;
    }
}
