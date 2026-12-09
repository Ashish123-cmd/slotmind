-- ---------------------------------------------------------------------------------------------
-- TEMPORARY SCHEMA BRIDGE (P-01 only).
--
-- P-01 must prove that the Addendum A seed loads, but the JPA entities do not exist until P-06.
-- Hibernate therefore has nothing to create, so the three tables are declared here with
-- CREATE TABLE IF NOT EXISTS. Because `spring.jpa.defer-datasource-initialization=true` runs this
-- script *after* the EntityManagerFactory is built, the statements become no-ops as soon as P-06
-- lets `ddl-auto=create-drop` own the schema - at which point this file can simply be deleted.
-- ---------------------------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS providers (
    id        VARCHAR(16)  NOT NULL PRIMARY KEY,
    name      VARCHAR(100) NOT NULL,
    specialty VARCHAR(32)  NOT NULL,
    status    VARCHAR(16)  NOT NULL
);

CREATE TABLE IF NOT EXISTS slots (
    id               VARCHAR(16) NOT NULL PRIMARY KEY,
    provider_id      VARCHAR(16) NOT NULL,
    start_time       TIMESTAMP   NOT NULL,
    duration_minutes INTEGER     NOT NULL,
    status           VARCHAR(16) NOT NULL,
    version          BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT fk_slots_provider FOREIGN KEY (provider_id) REFERENCES providers (id)
);

CREATE TABLE IF NOT EXISTS appointments (
    id               VARCHAR(16)  NOT NULL PRIMARY KEY,
    patient_name     VARCHAR(100) NOT NULL,
    appointment_type VARCHAR(16)  NOT NULL,
    status           VARCHAR(24)  NOT NULL,
    provider_id      VARCHAR(16)  NOT NULL,
    slot_id          VARCHAR(16)  NOT NULL,
    duration_minutes INTEGER      NOT NULL,
    created_at       TIMESTAMP    NOT NULL DEFAULT LOCALTIMESTAMP,
    CONSTRAINT fk_appointments_provider FOREIGN KEY (provider_id) REFERENCES providers (id),
    CONSTRAINT fk_appointments_slot FOREIGN KEY (slot_id) REFERENCES slots (id)
);
