package com.exteragram.messenger.pillstack.custom;

import java.util.Map;
import java.util.Set;

public final class WidgetSecretBindingTest {
    private static int count;
    private static void check(Set<Integer> expected, Map<Integer, String> old, Map<Integer, String> next) {
        if (!expected.equals(WidgetSecretBinding.retainedIds(old, next))) {
            throw new AssertionError("Widget secret binding case " + (count + 1));
        }
        count++;
    }
    public static void main(String[] args) {
        check(Set.of(10000), Map.of(10000, "request-a"), Map.of(10000, "request-a"));
        check(Set.of(), Map.of(10000, "request-a"), Map.of(10000, "request-b"));
        check(Set.of(), Map.of(10000, "request-a"), Map.of(10001, "request-a"));
        check(Set.of(), Map.of(10000, "request-a"), Map.of());
        check(Set.of(), Map.of(), Map.of(10000, "request-a"));
        check(Set.of(10001), Map.of(10000, "a", 10001, "b"), Map.of(10000, "c", 10001, "b"));
        check(Set.of(), Map.of(10000, "a", 10001, "b"), Map.of(10000, "b", 10001, "a"));
        check(Set.of(10000, 10001), Map.of(10000, "a", 10001, "b"), Map.of(10000, "a", 10001, "b"));
        System.out.println("Widget secret binding checks passed: " + count);
    }
}
