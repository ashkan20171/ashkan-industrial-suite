package com.ashkan.industrial.module;

import com.ashkan.industrial.persistence.Database;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public final class ModuleRepository {
    public record ModuleDefinition(long id, String code, String title, String icon, String category, String description, String status, boolean active) {}

    public List<ModuleDefinition> findAll() throws SQLException {
        List<ModuleDefinition> out = new ArrayList<>();
        String sql = "select id,code,title,icon,category,description,status,active from erp_modules order by sort_order,id";
        try (Connection c = Database.open(); PreparedStatement ps = c.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
            while (rs.next()) out.add(new ModuleDefinition(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5), rs.getString(6), rs.getString(7), rs.getBoolean(8)));
        }
        return out;
    }
}
