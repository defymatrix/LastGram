package com.exteragram.messenger.pillstack.custom;

import java.util.Map;
import java.util.HashSet;
import java.util.Set;

/** Retain a local secret only for the exact previously configured request and widget ID. */
final class WidgetSecretBinding {
    private WidgetSecretBinding() {}

    static Set<Integer> retainedIds(Map<Integer, String> oldRequests, Map<Integer, String> newRequests) {
        Set<Integer> result = new HashSet<>();
        for (Map.Entry<Integer, String> entry : newRequests.entrySet()) {
            String old = oldRequests.get(entry.getKey());
            if (old != null && old.equals(entry.getValue())) result.add(entry.getKey());
        }
        return result;
    }
}
