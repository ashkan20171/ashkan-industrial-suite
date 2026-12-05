package com.ashkan.industrial.history;

import java.util.*;

public final class ChangeHistory {
    public record Change(String field,Object before,Object after) {}
    private ChangeHistory() {}
    public static List<Change> diff(Map<String,Object> before, Map<String,Object> after){
        Set<String> keys=new LinkedHashSet<>(); keys.addAll(before.keySet()); keys.addAll(after.keySet());
        List<Change> result=new ArrayList<>();
        for(String key:keys){ if(!Objects.equals(before.get(key),after.get(key))) result.add(new Change(key,before.get(key),after.get(key))); }
        return result;
    }
}
