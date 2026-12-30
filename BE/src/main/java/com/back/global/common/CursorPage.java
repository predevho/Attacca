package com.back.global.common;

import java.util.List;
import java.util.function.Function;

/**
 * 이어서 읽는 목록 응답. {@code nextCursor}가 null이면 마지막이다.
 *
 * @param <C> 커서. 클라이언트는 내용을 해석하지 않고 그대로 돌려준다
 */
public record CursorPage<T, C>(List<T> items, C nextCursor) {

    /**
     * 하나 더 읽어 온 {@code rows}로 다음이 있는지 가린다.
     *
     * @param toItems 보여 줄 행들을 한 번에 응답으로 바꾼다. 다음이 있는지 보려고 읽은 행은 빠져 있다
     */
    public static <R, T, C> CursorPage<T, C> of(List<R> rows, int size, Function<R, C> cursorOf,
            Function<List<R>, List<T>> toItems) {
        boolean hasNext = rows.size() > size;
        List<R> page = hasNext ? rows.subList(0, size) : rows;
        return new CursorPage<>(toItems.apply(page), hasNext ? cursorOf.apply(page.get(size - 1)) : null);
    }

    public <U> CursorPage<U, C> map(Function<T, U> mapper) {
        return new CursorPage<>(items.stream().map(mapper).toList(), nextCursor);
    }
}
