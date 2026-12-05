package com.ashkan.industrial.repository;

import com.ashkan.industrial.persistence.TransactionService;
import com.ashkan.industrial.security.SecurityContext;
import java.sql.Connection;
import java.util.Objects;
import java.util.function.Function;

public abstract class BaseRepository {
    protected final SecurityContext security;
    protected BaseRepository(SecurityContext security){ this.security=Objects.requireNonNull(security); }
    protected void require(String permission){ if(!security.can(permission)) throw new SecurityException("Permission denied: "+permission); }
    protected <T> T transaction(Function<Connection,T> work){ try { return TransactionService.execute(work); } catch (java.sql.SQLException e) { throw new IllegalStateException("Database transaction failed", e); } }
    protected boolean sameCompany(Long companyId){ return security.isSuperAdmin() || Objects.equals(security.companyId(),companyId); }
}
