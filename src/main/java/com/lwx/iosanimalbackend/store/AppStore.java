package com.lwx.iosanimalbackend.store;

import jakarta.annotation.PostConstruct;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

@Component
public class AppStore {
    private final JdbcTemplate jdbcTemplate;

    public final List<Animal> animalCatalog = new ArrayList<>();

    public final Map<Long, String> userCodeMap = new ConcurrentHashMap<>();
    public final Map<Long, Long> userCurrentAnimal = new ConcurrentHashMap<>();
    public final Map<Long, List<ScheduleTask>> scheduleByUser = new ConcurrentHashMap<>();
    public final Map<Long, List<Anniversary>> anniversaryByUser = new ConcurrentHashMap<>();
    public final Map<Long, List<PrepItem>> prepByUser = new ConcurrentHashMap<>();
    public final Map<Long, List<FunSession>> sessionByUser = new ConcurrentHashMap<>();
    public final Map<Long, List<FunRecord>> recordBySession = new ConcurrentHashMap<>();
    public final Map<Long, MediaAsset> mediaById = new ConcurrentHashMap<>();
    public final Map<String, Instant> idempotencyKeys = new ConcurrentHashMap<>();

    public final AtomicLong userSeq = new AtomicLong(1000);
    public final AtomicLong scheduleSeq = new AtomicLong(100);
    public final AtomicLong anniversarySeq = new AtomicLong(200);
    public final AtomicLong prepSeq = new AtomicLong(300);
    public final AtomicLong sessionSeq = new AtomicLong(400);
    public final AtomicLong recordSeq = new AtomicLong(500);
    public final AtomicLong mediaSeq = new AtomicLong(600);

    public AppStore(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @PostConstruct
    public void init() {
        initSchema();
        seedAnimalCatalog();
        loadFromDb();
    }

    private void initSchema() {
        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS seq_counter (
                  name VARCHAR(64) PRIMARY KEY,
                  value BIGINT NOT NULL
                )
                """);

        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS app_user (
                  user_id BIGINT PRIMARY KEY,
                  wechat_code VARCHAR(255) NOT NULL
                )
                """);

        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS animal_catalog (
                  id BIGINT PRIMARY KEY,
                  name VARCHAR(64) NOT NULL,
                  symbol VARCHAR(64) NOT NULL,
                  sort_no INT NOT NULL,
                  enabled TINYINT(1) NOT NULL
                )
                """);

        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS user_current_animal (
                  user_id BIGINT PRIMARY KEY,
                  animal_id BIGINT NOT NULL
                )
                """);

        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS schedule_task (
                  id BIGINT PRIMARY KEY,
                  user_id BIGINT NOT NULL,
                  title VARCHAR(255),
                  note TEXT,
                  start_time VARCHAR(64),
                  end_time VARCHAR(64),
                  all_day TINYINT(1) NOT NULL,
                  completed TINYINT(1) NOT NULL,
                  timezone VARCHAR(64)
                )
                """);

        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS anniversary (
                  id BIGINT PRIMARY KEY,
                  user_id BIGINT NOT NULL,
                  name VARCHAR(255),
                  target_date VARCHAR(32),
                  type VARCHAR(64),
                  note TEXT,
                  remind_rule VARCHAR(64)
                )
                """);

        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS prep_item (
                  id BIGINT PRIMARY KEY,
                  user_id BIGINT NOT NULL,
                  anniversary_id BIGINT NOT NULL,
                  title VARCHAR(255),
                  content TEXT,
                  status VARCHAR(32),
                  updated_at VARCHAR(64)
                )
                """);

        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS fun_session (
                  id BIGINT PRIMARY KEY,
                  user_id BIGINT NOT NULL,
                  mode VARCHAR(32),
                  theme_color VARCHAR(32),
                  session_date VARCHAR(32),
                  status VARCHAR(32)
                )
                """);

        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS fun_record (
                  id BIGINT PRIMARY KEY,
                  session_id BIGINT NOT NULL,
                  record_title VARCHAR(255),
                  record_text TEXT,
                  record_time VARCHAR(64)
                )
                """);

        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS media_asset (
                  id BIGINT PRIMARY KEY,
                  biz_type VARCHAR(64),
                  biz_id BIGINT,
                  file_key VARCHAR(255),
                  file_url VARCHAR(512),
                  status VARCHAR(32)
                )
                """);
    }

    private void seedAnimalCatalog() {
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM animal_catalog", Integer.class);
        if (count != null && count > 0) {
            return;
        }
        jdbcTemplate.update("INSERT INTO animal_catalog(id,name,symbol,sort_no,enabled) VALUES(?,?,?,?,?)", 1L, "Fox", "hare.fill", 1, 1);
        jdbcTemplate.update("INSERT INTO animal_catalog(id,name,symbol,sort_no,enabled) VALUES(?,?,?,?,?)", 2L, "Cat", "pawprint.fill", 2, 1);
        jdbcTemplate.update("INSERT INTO animal_catalog(id,name,symbol,sort_no,enabled) VALUES(?,?,?,?,?)", 3L, "Koala", "leaf.fill", 3, 1);
        jdbcTemplate.update("INSERT INTO animal_catalog(id,name,symbol,sort_no,enabled) VALUES(?,?,?,?,?)", 4L, "Panda", "pawprint.fill", 4, 1);
        jdbcTemplate.update("INSERT INTO animal_catalog(id,name,symbol,sort_no,enabled) VALUES(?,?,?,?,?)", 5L, "Dog", "tortoise.fill", 5, 1);
    }

    private void loadFromDb() {
        clearMemory();

        jdbcTemplate.query("SELECT user_id, wechat_code FROM app_user", rs -> {
            userCodeMap.put(rs.getLong("user_id"), rs.getString("wechat_code"));
        });

        jdbcTemplate.query("SELECT user_id, animal_id FROM user_current_animal", rs -> {
            userCurrentAnimal.put(rs.getLong("user_id"), rs.getLong("animal_id"));
        });

        animalCatalog.addAll(jdbcTemplate.query(
                "SELECT id,name,symbol,sort_no,enabled FROM animal_catalog ORDER BY sort_no ASC",
                (rs, rowNum) -> new Animal(
                        rs.getLong("id"),
                        rs.getString("name"),
                        rs.getString("symbol"),
                        rs.getInt("sort_no"),
                        rs.getBoolean("enabled")
                )));

        jdbcTemplate.query("SELECT * FROM schedule_task", (rs, rowNum) -> readSchedule(rs))
                .forEach(item -> scheduleList(item.userId).add(item));
        jdbcTemplate.query("SELECT * FROM anniversary", (rs, rowNum) -> readAnniversary(rs))
                .forEach(item -> anniversaryList(item.userId).add(item));
        jdbcTemplate.query("SELECT * FROM prep_item", (rs, rowNum) -> readPrep(rs))
                .forEach(item -> prepList(item.userId).add(item));
        jdbcTemplate.query("SELECT * FROM fun_session", (rs, rowNum) -> readSession(rs))
                .forEach(item -> sessionList(item.userId).add(item));
        jdbcTemplate.query("SELECT * FROM fun_record", (rs, rowNum) -> readRecord(rs))
                .forEach(item -> recordList(item.sessionId).add(item));
        jdbcTemplate.query("SELECT * FROM media_asset", (rs, rowNum) -> readMedia(rs))
                .forEach(item -> mediaById.put(item.id, item));

        loadSeq("user_seq", userSeq, 1000L);
        loadSeq("schedule_seq", scheduleSeq, 100L);
        loadSeq("anniversary_seq", anniversarySeq, 200L);
        loadSeq("prep_seq", prepSeq, 300L);
        loadSeq("session_seq", sessionSeq, 400L);
        loadSeq("record_seq", recordSeq, 500L);
        loadSeq("media_seq", mediaSeq, 600L);
    }

    private void clearMemory() {
        userCodeMap.clear();
        userCurrentAnimal.clear();
        scheduleByUser.clear();
        anniversaryByUser.clear();
        prepByUser.clear();
        sessionByUser.clear();
        recordBySession.clear();
        mediaById.clear();
        animalCatalog.clear();
    }

    private void loadSeq(String name, AtomicLong seq, long defaultValue) {
        List<Long> list = jdbcTemplate.query("SELECT value FROM seq_counter WHERE name=?", (rs, rowNum) -> rs.getLong("value"), name);
        if (list.isEmpty()) {
            seq.set(defaultValue);
            upsertSeq(name, defaultValue);
        } else {
            seq.set(list.getFirst());
        }
    }

    private void upsertSeq(String name, long value) {
        jdbcTemplate.update(
                "INSERT INTO seq_counter(name, value) VALUES(?, ?) ON DUPLICATE KEY UPDATE value=VALUES(value)",
                name,
                value
        );
    }

    public synchronized void persist() {
        jdbcTemplate.update("DELETE FROM app_user");
        for (Map.Entry<Long, String> entry : userCodeMap.entrySet()) {
            jdbcTemplate.update("INSERT INTO app_user(user_id, wechat_code) VALUES(?, ?)", entry.getKey(), entry.getValue());
        }

        jdbcTemplate.update("DELETE FROM user_current_animal");
        for (Map.Entry<Long, Long> entry : userCurrentAnimal.entrySet()) {
            jdbcTemplate.update("INSERT INTO user_current_animal(user_id, animal_id) VALUES(?, ?)", entry.getKey(), entry.getValue());
        }

        jdbcTemplate.update("DELETE FROM schedule_task");
        for (Map.Entry<Long, List<ScheduleTask>> entry : scheduleByUser.entrySet()) {
            for (ScheduleTask task : entry.getValue()) {
                jdbcTemplate.update(
                        "INSERT INTO schedule_task(id,user_id,title,note,start_time,end_time,all_day,completed,timezone) VALUES(?,?,?,?,?,?,?,?,?)",
                        task.id,
                        entry.getKey(),
                        task.title,
                        task.note,
                        stringify(task.startTime),
                        stringify(task.endTime),
                        bool(task.allDay),
                        bool(task.completed),
                        task.timezone
                );
            }
        }

        jdbcTemplate.update("DELETE FROM anniversary");
        for (Map.Entry<Long, List<Anniversary>> entry : anniversaryByUser.entrySet()) {
            for (Anniversary item : entry.getValue()) {
                jdbcTemplate.update(
                        "INSERT INTO anniversary(id,user_id,name,target_date,type,note,remind_rule) VALUES(?,?,?,?,?,?,?)",
                        item.id,
                        entry.getKey(),
                        item.name,
                        stringify(item.targetDate),
                        item.type,
                        item.note,
                        item.remindRule
                );
            }
        }

        jdbcTemplate.update("DELETE FROM prep_item");
        for (Map.Entry<Long, List<PrepItem>> entry : prepByUser.entrySet()) {
            for (PrepItem item : entry.getValue()) {
                jdbcTemplate.update(
                        "INSERT INTO prep_item(id,user_id,anniversary_id,title,content,status,updated_at) VALUES(?,?,?,?,?,?,?)",
                        item.id,
                        entry.getKey(),
                        item.anniversaryId,
                        item.title,
                        item.content,
                        item.status,
                        stringify(item.updatedAt)
                );
            }
        }

        jdbcTemplate.update("DELETE FROM fun_session");
        for (Map.Entry<Long, List<FunSession>> entry : sessionByUser.entrySet()) {
            for (FunSession item : entry.getValue()) {
                jdbcTemplate.update(
                        "INSERT INTO fun_session(id,user_id,mode,theme_color,session_date,status) VALUES(?,?,?,?,?,?)",
                        item.id,
                        entry.getKey(),
                        item.mode,
                        item.themeColor,
                        stringify(item.sessionDate),
                        item.status
                );
            }
        }

        jdbcTemplate.update("DELETE FROM fun_record");
        for (Map.Entry<Long, List<FunRecord>> entry : recordBySession.entrySet()) {
            for (FunRecord item : entry.getValue()) {
                jdbcTemplate.update(
                        "INSERT INTO fun_record(id,session_id,record_title,record_text,record_time) VALUES(?,?,?,?,?)",
                        item.id,
                        item.sessionId,
                        item.recordTitle,
                        item.recordText,
                        stringify(item.recordTime)
                );
            }
        }

        jdbcTemplate.update("DELETE FROM media_asset");
        for (MediaAsset item : mediaById.values()) {
            jdbcTemplate.update(
                    "INSERT INTO media_asset(id,biz_type,biz_id,file_key,file_url,status) VALUES(?,?,?,?,?,?)",
                    item.id,
                    item.bizType,
                    item.bizId,
                    item.fileKey,
                    item.fileUrl,
                    item.status
            );
        }

        upsertSeq("user_seq", userSeq.get());
        upsertSeq("schedule_seq", scheduleSeq.get());
        upsertSeq("anniversary_seq", anniversarySeq.get());
        upsertSeq("prep_seq", prepSeq.get());
        upsertSeq("session_seq", sessionSeq.get());
        upsertSeq("record_seq", recordSeq.get());
        upsertSeq("media_seq", mediaSeq.get());
    }

    private int bool(boolean value) {
        return value ? 1 : 0;
    }

    private String stringify(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private ScheduleTask readSchedule(ResultSet rs) throws SQLException {
        ScheduleTask item = new ScheduleTask();
        item.id = rs.getLong("id");
        item.userId = rs.getLong("user_id");
        item.title = rs.getString("title");
        item.note = rs.getString("note");
        item.startTime = parseOffset(rs.getString("start_time"));
        item.endTime = parseOffset(rs.getString("end_time"));
        item.allDay = rs.getBoolean("all_day");
        item.completed = rs.getBoolean("completed");
        item.timezone = rs.getString("timezone");
        return item;
    }

    private Anniversary readAnniversary(ResultSet rs) throws SQLException {
        Anniversary item = new Anniversary();
        item.id = rs.getLong("id");
        item.userId = rs.getLong("user_id");
        item.name = rs.getString("name");
        item.targetDate = parseDate(rs.getString("target_date"));
        item.type = rs.getString("type");
        item.note = rs.getString("note");
        item.remindRule = rs.getString("remind_rule");
        return item;
    }

    private PrepItem readPrep(ResultSet rs) throws SQLException {
        PrepItem item = new PrepItem();
        item.id = rs.getLong("id");
        item.userId = rs.getLong("user_id");
        item.anniversaryId = rs.getLong("anniversary_id");
        item.title = rs.getString("title");
        item.content = rs.getString("content");
        item.status = rs.getString("status");
        item.updatedAt = parseOffset(rs.getString("updated_at"));
        return item;
    }

    private FunSession readSession(ResultSet rs) throws SQLException {
        FunSession item = new FunSession();
        item.id = rs.getLong("id");
        item.userId = rs.getLong("user_id");
        item.mode = rs.getString("mode");
        item.themeColor = rs.getString("theme_color");
        item.sessionDate = parseDate(rs.getString("session_date"));
        item.status = rs.getString("status");
        return item;
    }

    private FunRecord readRecord(ResultSet rs) throws SQLException {
        FunRecord item = new FunRecord();
        item.id = rs.getLong("id");
        item.sessionId = rs.getLong("session_id");
        item.recordTitle = rs.getString("record_title");
        item.recordText = rs.getString("record_text");
        item.recordTime = parseOffset(rs.getString("record_time"));
        return item;
    }

    private MediaAsset readMedia(ResultSet rs) throws SQLException {
        MediaAsset item = new MediaAsset();
        item.id = rs.getLong("id");
        item.bizType = rs.getString("biz_type");
        item.bizId = rs.getLong("biz_id");
        item.fileKey = rs.getString("file_key");
        item.fileUrl = rs.getString("file_url");
        item.status = rs.getString("status");
        return item;
    }

    private OffsetDateTime parseOffset(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return OffsetDateTime.parse(raw);
    }

    private LocalDate parseDate(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return LocalDate.parse(raw);
    }

    public List<ScheduleTask> scheduleList(long userId) {
        return scheduleByUser.computeIfAbsent(userId, ignored -> new ArrayList<>());
    }

    public List<Anniversary> anniversaryList(long userId) {
        return anniversaryByUser.computeIfAbsent(userId, ignored -> new ArrayList<>());
    }

    public List<PrepItem> prepList(long userId) {
        return prepByUser.computeIfAbsent(userId, ignored -> new ArrayList<>());
    }

    public List<FunSession> sessionList(long userId) {
        return sessionByUser.computeIfAbsent(userId, ignored -> new ArrayList<>());
    }

    public List<FunRecord> recordList(long sessionId) {
        return recordBySession.computeIfAbsent(sessionId, ignored -> new ArrayList<>());
    }

    public record Animal(long id, String name, String symbol, int sortNo, boolean enabled) {
    }

    public static class ScheduleTask {
        public long id;
        public long userId;
        public String title;
        public String note;
        public OffsetDateTime startTime;
        public OffsetDateTime endTime;
        public boolean allDay;
        public boolean completed;
        public String timezone;
    }

    public static class Anniversary {
        public long id;
        public long userId;
        public String name;
        public LocalDate targetDate;
        public String type;
        public String note;
        public String remindRule;
    }

    public static class PrepItem {
        public long id;
        public long userId;
        public long anniversaryId;
        public String title;
        public String content;
        public String status;
        public OffsetDateTime updatedAt;
    }

    public static class FunSession {
        public long id;
        public long userId;
        public String mode;
        public String themeColor;
        public LocalDate sessionDate;
        public String status;
    }

    public static class FunRecord {
        public long id;
        public long sessionId;
        public String recordTitle;
        public String recordText;
        public OffsetDateTime recordTime;
    }

    public static class MediaAsset {
        public long id;
        public String bizType;
        public long bizId;
        public String fileKey;
        public String fileUrl;
        public String status;
    }
}
