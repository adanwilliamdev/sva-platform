package sva.db;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** Acesso JDBC mínimo: pool de conexões próprio + helpers de consulta. Só JDK (+ driver do PostgreSQL). */
public final class Db implements AutoCloseable {

    @FunctionalInterface
    public interface RowMapper<T> {
        T map(ResultSet rs) throws SQLException;
    }

    private final String url;
    private final String user;
    private final String password;
    private final int max;
    private final BlockingQueue<Connection> idle;
    private final AtomicInteger created = new AtomicInteger();

    public Db(String url, String user, String password, int poolSize) {
        this.url = url;
        this.user = user;
        this.password = password;
        this.max = Math.max(1, poolSize);
        this.idle = new ArrayBlockingQueue<>(max);
    }

    private Connection borrow() throws SQLException {
        try {
            while (true) {
                Connection c = idle.poll();
                if (c != null) {
                    if (c.isValid(1)) {
                        return c;
                    }
                    discard(c);
                    continue;
                }
                if (created.incrementAndGet() <= max) {
                    try {
                        Connection fresh = DriverManager.getConnection(url, user, password);
                        fresh.setAutoCommit(true);
                        return fresh;
                    } catch (SQLException e) {
                        created.decrementAndGet();
                        throw e;
                    }
                }
                created.decrementAndGet();
                c = idle.poll(10, TimeUnit.SECONDS);
                if (c == null) {
                    throw new SQLException("Pool de conexões esgotado");
                }
                if (c.isValid(1)) {
                    return c;
                }
                discard(c);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new SQLException("Interrompido aguardando conexão", e);
        }
    }

    private void discard(Connection c) {
        created.decrementAndGet();
        try {
            c.close();
        } catch (SQLException ignored) {
            // conexão já inválida
        }
    }

    private void giveBack(Connection c) {
        if (!idle.offer(c)) {
            discard(c);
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
        Connection c = null;
        try {
            c = borrow();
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
        } catch (SQLException e) {
            throw new DbException(e);
        } finally {
            if (c != null) {
                giveBack(c);
            }
        }
    }

    public <T> Optional<T> queryOne(String sql, RowMapper<T> mapper, Object... params) {
        List<T> rows = query(sql, mapper, params);
        return rows.isEmpty() ? Optional.empty() : Optional.ofNullable(rows.get(0));
    }

    /** INSERT/UPDATE/DELETE; devolve o número de linhas afetadas. */
    public int update(String sql, Object... params) {
        Connection c = null;
        try {
            c = borrow();
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                bind(ps, params);
                return ps.executeUpdate();
            }
        } catch (SQLException e) {
            throw new DbException(e);
        } finally {
            if (c != null) {
                giveBack(c);
            }
        }
    }

    /** Executa um script com vários comandos (usado para o schema). */
    public void executeScript(String script) {
        Connection c = null;
        try {
            c = borrow();
            try (var st = c.createStatement()) {
                for (String stmt : script.split(";\\s*(\\r?\\n|$)")) {
                    String s = stmt.lines().filter(l -> !l.strip().startsWith("--")).reduce("", (a, b) -> a + b + "\n").strip();
                    if (!s.isEmpty()) {
                        st.execute(s);
                    }
                }
            }
        } catch (SQLException e) {
            throw new DbException(e);
        } finally {
            if (c != null) {
                giveBack(c);
            }
        }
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
        Connection c;
        while ((c = idle.poll()) != null) {
            discard(c);
        }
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
