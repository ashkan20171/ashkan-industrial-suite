package com.ashkan.industrial.security;

import java.util.Set;

public final class SecurityContext {
    private final String username; private final Set<String> permissions; private final boolean superAdmin;
    private final Long companyId, branchId, unitId; private final String sessionToken;
    public SecurityContext(String username, Set<String> permissions, boolean superAdmin, Long companyId, Long branchId, Long unitId) {
        this(username, permissions, superAdmin, companyId, branchId, unitId, null);
    }
    public SecurityContext(String username, Set<String> permissions, boolean superAdmin, Long companyId, Long branchId, Long unitId, String sessionToken) {
        this.username=username; this.permissions=Set.copyOf(permissions); this.superAdmin=superAdmin; this.companyId=companyId; this.branchId=branchId; this.unitId=unitId; this.sessionToken=sessionToken;
    }
    public String username(){return username;} public boolean isSuperAdmin(){return superAdmin;}
    public boolean can(String permission){return superAdmin || permissions.contains(permission);}
    public static SecurityContext get(){ return Holder.INSTANCE; }
    public boolean allowed(String permission){ return can(permission); }
    public boolean superAdmin(){ return isSuperAdmin(); }
    public Set<String> permissions(){ return permissions; }
    public Set<Long> companies(){ return companyId == null ? Set.of() : Set.of(companyId); }
    public static void setCurrent(SecurityContext context){ Holder.INSTANCE = context; }
    public static void clear(){ Holder.INSTANCE = null; }
    public Long companyId(){return companyId;} public Long branchId(){return branchId;} public Long unitId(){return unitId;}
    public boolean hasScope(){return superAdmin || companyId!=null;}
    public boolean canAccess(Long company,Long branch,Long unit){
        if(superAdmin) return true;
        if(companyId==null || !java.util.Objects.equals(companyId,company)) return false;
        if(branchId!=null && !java.util.Objects.equals(branchId,branch)) return false;
        if(unitId!=null && !java.util.Objects.equals(unitId,unit)) return false;
        return true;
    }
    public String sessionToken(){return sessionToken;}
    private static final class Holder { private static SecurityContext INSTANCE; }
}
