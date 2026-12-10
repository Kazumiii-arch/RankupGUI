package com.kazumiii.rankupgui.data;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.bukkit.configuration.ConfigurationSection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** MySQL or MariaDB, so every server of a network shares the same ranks, prestige and points. */
public final class MysqlStorage implements Storage {

    private final HikariDataSource pool;
    private final String table;

    public MysqlStorage(ConfigurationSection c) throws SQLException {
        String prefix = c.getString("table-prefix", "rankupgui_").replaceAll("[^A-Za-z0-9_]", "");
        this.table = prefix + "players";
        HikariConfig h = new HikariConfig();
        h.setPoolName("RankupGUI");
        h.setDriverClassName("com.mysql.cj.jdbc.Driver");
        h.setJdbcUrl("jdbc:mysql://" + c.getString("host", "localhost") + ":" + c.getInt("port", 3306) + "/"
                + c.getString("database", "minecraft") + "?useSSL=" + c.getBoolean("use-ssl", false)
                + "&allowPublicKeyRetrieval=true&characterEncoding=utf8&useUnicode=true");
        h.setUsername(c.getString("username", "root"));
        h.setPassword(c.getString("password", ""));
        h.setMaximumPoolSize(Math.max(2, c.getInt("pool-size", 6)));
        h.setMinimumIdle(1);
        h.setConnectionTimeout(10_000);
        h.setMaxLifetime(1_500_000);
        h.addDataSourceProperty("cachePrepStmts", "true");
        h.addDataSourceProperty("prepStmtCacheSize", "100");
        this.pool = new HikariDataSource(h);
        try (Connection con = pool.getConnection(); Statement st = con.createStatement()) {
            st.executeUpdate("CREATE TABLE IF NOT EXISTS `" + table + "` ("
                    + "uuid CHAR(36) NOT NULL PRIMARY KEY,"
                    + "name VARCHAR(16) NOT NULL,"
                    + "rank_id VARCHAR(64) NOT NULL,"
                    + "rank_index INT NOT NULL DEFAULT 0,"
                    + "rank_since BIGINT NOT NULL,"
                    + "prestige INT NOT NULL DEFAULT 0,"
                    + "points BIGINT NOT NULL DEFAULT 0,"
                    + "auto_rankup TINYINT NOT NULL DEFAULT 0,"
                    + "donor TEXT,"
                    + "quests TEXT,"
                    + "purchases TEXT,"
                    + "updated BIGINT NOT NULL,"
                    + "INDEX idx_prestige (prestige, rank_index),"
                    + "INDEX idx_points (points)"
                    + ") CHARACTER SET utf8mb4");
        } catch (SQLException e) {
            pool.close();
            throw e;
        }
    }

    @Override
    public Saved read(UUID uuid) throws SQLException {
        try (Connection con = pool.getConnection();
             PreparedStatement ps = con.prepareStatement("SELECT * FROM `" + table + "` WHERE uuid = ?")) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? row(rs) : null;
            }
        }
    }

    @Override
    public void write(Saved d) throws SQLException {
        try (Connection con = pool.getConnection();
             PreparedStatement ps = con.prepareStatement("INSERT INTO `" + table + "` (uuid, name, rank_id, rank_index, rank_since, prestige, points,"
                     + " auto_rankup, donor, quests, purchases, updated) VALUES (?,?,?,?,?,?,?,?,?,?,?,?) ON DUPLICATE KEY UPDATE"
                     + " name = VALUES(name), rank_id = VALUES(rank_id), rank_index = VALUES(rank_index), rank_since = VALUES(rank_since),"
                     + " prestige = VALUES(prestige), points = VALUES(points), auto_rankup = VALUES(auto_rankup), donor = VALUES(donor),"
                     + " quests = VALUES(quests), purchases = VALUES(purchases), updated = VALUES(updated)")) {
            ps.setString(1, d.uuid().toString());
            ps.setString(2, d.name() == null ? "?" : d.name().length() > 16 ? d.name().substring(0, 16) : d.name());
            ps.setString(3, d.rank());
            ps.setInt(4, d.rankIndex());
            ps.setLong(5, d.rankSince());
            ps.setInt(6, d.prestige());
            ps.setLong(7, d.points());
            ps.setBoolean(8, d.autoRankup());
            ps.setString(9, String.join(",", d.donor()));
            ps.setString(10, join(d.quests()));
            ps.setString(11, join(d.purchases()));
            ps.setLong(12, System.currentTimeMillis());
            ps.executeUpdate();
        }
    }

    @Override
    public List<Saved> all() throws SQLException {
        return query("SELECT * FROM `" + table + "`", 0);
    }

    @Override
    public List<Saved> top(String board, int limit) throws SQLException {
        String order = board.equals("points") ? "points DESC" : "prestige DESC, rank_index DESC";
        return query("SELECT * FROM `" + table + "` ORDER BY " + order + ", rank_since ASC LIMIT ?", Math.max(1, limit));
    }

    /** How many players are ahead of this one on a board. */
    public int better(String board, Saved me) throws SQLException {
        String where = board.equals("points") ? "points > ?" : "prestige > ? OR (prestige = ? AND rank_index > ?)";
        try (Connection con = pool.getConnection(); PreparedStatement ps = con.prepareStatement("SELECT COUNT(*) FROM `" + table + "` WHERE " + where)) {
            if (board.equals("points")) {
                ps.setLong(1, me.points());
            } else {
                ps.setInt(1, me.prestige());
                ps.setInt(2, me.prestige());
                ps.setInt(3, me.rankIndex());
            }
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    private List<Saved> query(String sql, int limit) throws SQLException {
        List<Saved> out = new ArrayList<>();
        try (Connection con = pool.getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
            if (limit > 0) ps.setInt(1, limit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) out.add(row(rs));
            }
        }
        return out;
    }

    private static Saved row(ResultSet rs) throws SQLException {
        String donor = rs.getString("donor");
        Map<Integer, Long> quests = new HashMap<>();
        split(rs.getString("quests")).forEach((k, v) -> {
            try {
                quests.put(Integer.parseInt(k), Long.parseLong(v));
            } catch (NumberFormatException ignored) {
            }
        });
        Map<String, Integer> bought = new HashMap<>();
        split(rs.getString("purchases")).forEach((k, v) -> {
            try {
                bought.put(k, Integer.parseInt(v));
            } catch (NumberFormatException ignored) {
            }
        });
        return new Saved(UUID.fromString(rs.getString("uuid")), rs.getString("name"), rs.getString("rank_id"), rs.getInt("rank_index"),
                rs.getLong("rank_since"), rs.getInt("prestige"), rs.getLong("points"), rs.getBoolean("auto_rankup"),
                donor == null || donor.isBlank() ? new ArrayList<>() : new ArrayList<>(Arrays.asList(donor.split(","))), quests, bought);
    }

    /** {a=1, b=2} as "a=1;b=2". */
    private static String join(Map<?, ?> map) {
        StringBuilder sb = new StringBuilder();
        map.forEach((k, v) -> {
            if (sb.length() > 0) sb.append(';');
            sb.append(k).append('=').append(v);
        });
        return sb.toString();
    }

    private static Map<String, String> split(String s) {
        Map<String, String> out = new HashMap<>();
        if (s == null || s.isBlank()) return out;
        for (String part : s.split(";")) {
            int eq = part.indexOf('=');
            if (eq > 0) out.put(part.substring(0, eq), part.substring(eq + 1));
        }
        return out;
    }

    @Override
    public String name() {
        return "MySQL";
    }

    @Override
    public void close() {
        pool.close();
    }
}
