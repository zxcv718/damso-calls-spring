-- ShedLock 락 테이블 — Hibernate 엔티티가 아니라 schema.sql로 생성 (H2·PostgreSQL 공용 이식형 DDL)
CREATE TABLE IF NOT EXISTS shedlock (
    name VARCHAR(64) NOT NULL,
    lock_until TIMESTAMP NOT NULL,
    locked_at TIMESTAMP NOT NULL,
    locked_by VARCHAR(255) NOT NULL,
    PRIMARY KEY (name)
);
