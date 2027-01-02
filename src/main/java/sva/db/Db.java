package sva.db;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import org.flywaydb.core.Flyway;

/** Acesso JDBC mínimo: pool HikariCP, migrações Flyway, transações e helpers de consulta. */
public final class Db implements AutoCloseable {

    @FunctionalInterface
    public interface RowMapper<T> {
        T map(ResultSet rs) throws SQLException;
    }

    private final HikariDataSource pool;
    /** Conexão da transação em andamento nesta thread, se houver. */
    private final ThreadLocal<Connection> current = new ThreadLocal<>();

    public Db(String url, String user, String password, int poolSize) {
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl(url);
        config.setUsername(user);
        config.setPassword(password);
        config.setMaximumPoolSize(Math.max(1, poolSize));
        config.setMinimumIdle(1);
        config.setConnectionTimeout(3000);
        config.setInitializationFailTimeout(-1); // a aplicação sobe e /health acusa o banco fora
        this.pool = new HikariDataSource(config);
    }

    /** Aplica as migrações pendentes de {@code resources/db/migration}. */
    public void migrate() {
        Flyway.configure().dataSource(pool).locations("classpath:db/migration")
                .baselineOnMigrate(true).baselineVersion("0").load().migrate();
    }

    @FunctionalInterface
    private interface Work<T> {
        T run(Connection c) throws SQLException;
    }

    private <T> T with(Work<T> work) {
        Connection bound = current.get();
        try {
            if (bound != null) {
                return work.run(bound);
            }
            try (Connection c = pool.getConnection()) {
                return work.run(c);
            }
        } catch (SQLException e) {
            throw new DbException(e);
        }
    }

    /** Executa {@code body} numa transação: confirma no fim, desfaz se lançar exceção. */
    public <T> T transaction(Supplier<T> body) {
        if (current.get() != null) {
            return body.get(); // já dentro de uma transação
        }
        try (Connection c = pool.getConnection()) {
            c.setAutoCommit(false);
            current.set(c);
            boolean done = false;
            try {
                T result = body.get();
                c.commit();
                done = true;
                return result;
            } finally {
                current.remove();
                if (!done) {
                    c.rollback();
                }
                c.setAutoCommit(true);
            }
        } catch (SQLException e) {
            throw new DbException(e);
        }
    }

    private static void bind(PreparedStatement ps, Object[] params) throws SQLException {
        for (int i = 0; i < params.length; i++) {
            Object p = params[i];
            if (p instanceof Instant t) {
                p = OffsetDateTime.ofInstant(t, ZoneOffset.UTC);
            }
            ps.setObject(i + 1, p);
        }
    }

    public <T> List<T> query(String sql, RowMapper<T> mapper, Object... params) {
        return with(c -> {
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                bind(ps, params);
                try (ResultSet rs = ps.executeQuery()) {
                    List<T> out = new ArrayList<>();
                    while (rs.next()) {
                        out.add(mapper.map(rs));
                    }
                    return out;
                }
            }
        });
    }

    public <T> Optional<T> queryOne(String sql, RowMapper<T> mapper, Object... params) {
        List<T> rows = query(sql, mapper, params);
        return rows.isEmpty() ? Optional.empty() : Optional.ofNullable(rows.get(0));
    }

    /** INSERT/UPDATE/DELETE; devolve o número de linhas afetadas. */
    public int update(String sql, Object... params) {
        return with(c -> {
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                bind(ps, params);
                return ps.executeUpdate();
            }
        });
    }

    public boolean ping() {
        try {
            return queryOne("select 1", rs -> rs.getInt(1)).isPresent();
        } catch (RuntimeException e) {
            return false;
        }
    }

    @Override
    public void close() {
        pool.close();
    }

    /** Violação de constraint única/FK (SQLSTATE 23xxx). */
    public static boolean isIntegrityViolation(RuntimeException e) {
        return e instanceof DbException d && d.getCause() instanceof SQLException s
                && s.getSQLState() != null && s.getSQLState().startsWith("23");
    }

    public static final class DbException extends RuntimeException {
    private static final long serialVersionUID = 1L;

        public DbException(SQLException cause) {
            super(cause.getMessage(), cause);
        }
    }

    // --- leitura tolerante de colunas ---

    public static Instant instant(ResultSet rs, String col) throws SQLException {
        OffsetDateTime t = rs.getObject(col, OffsetDateTime.class);
        return t == null ? null : t.toInstant();
    }

    public static Integer integer(ResultSet rs, String col) throws SQLException {
        int v = rs.getInt(col);
        return rs.wasNull() ? null : v;
    }

    public static Double dbl(ResultSet rs, String col) throws SQLException {
        double v = rs.getDouble(col);
        return rs.wasNull() ? null : v;
    }
}
