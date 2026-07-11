package com.voidcode.picjava.store;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class PictureRepository {

    private static final String COLUMNS =
            "id, filename, orig_name, mime_type, size, uploaded_at, width, height";

    private static final RowMapper<Picture> MAPPER = PictureRepository::mapRow;

    private final JdbcTemplate jdbc;

    public PictureRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static Picture mapRow(ResultSet rs, int rowNum) throws SQLException {
        return new Picture(
                rs.getString("id"),
                rs.getString("filename"),
                rs.getString("orig_name"),
                rs.getString("mime_type"),
                rs.getLong("size"),
                rs.getInt("width"),
                rs.getInt("height"),
                Instant.ofEpochSecond(rs.getLong("uploaded_at")));
    }

    public void add(Picture p) {
        jdbc.update(
                "INSERT INTO pictures (" + COLUMNS + ") VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                p.id(), p.filename(), p.origName(), p.mimeType(), p.size(),
                p.uploadedAt().getEpochSecond(), p.width(), p.height());
    }

    public long count() {
        Long n = jdbc.queryForObject("SELECT COUNT(*) FROM pictures", Long.class);
        return n == null ? 0 : n;
    }

    public long totalSize() {
        Long n = jdbc.queryForObject("SELECT COALESCE(SUM(size), 0) FROM pictures", Long.class);
        return n == null ? 0 : n;
    }

    public List<Picture> listPage(long offset, long limit) {
        return jdbc.query(
                "SELECT " + COLUMNS + " FROM pictures ORDER BY uploaded_at DESC LIMIT ? OFFSET ?",
                MAPPER, limit, offset);
    }

    /** Deletes the picture and returns its metadata so callers can remove files from disk. */
    public Optional<Picture> deleteById(String id) {
        Optional<Picture> pic = jdbc.query(
                "SELECT " + COLUMNS + " FROM pictures WHERE id = ?", MAPPER, id
        ).stream().findFirst();
        pic.ifPresent(p -> jdbc.update("DELETE FROM pictures WHERE id = ?", id));
        return pic;
    }
}
