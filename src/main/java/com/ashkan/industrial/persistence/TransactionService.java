package com.ashkan.industrial.persistence;

import java.sql.Connection; import java.sql.SQLException; import java.util.function.Function;

public final class TransactionService {
    private TransactionService() {}
    public static <T> T execute(Function<Connection,T> work) throws SQLException {
        try(Connection c=Database.open()) { boolean old=c.getAutoCommit(); c.setAutoCommit(false); try { T result=work.apply(c); c.commit(); return result; } catch(RuntimeException|Error e){try{c.rollback();}catch(SQLException ignored){} throw e;} finally {c.setAutoCommit(old);} }
    }
}
