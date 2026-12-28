CREATE TABLE connection (
    id                 BIGINT       NOT NULL AUTO_INCREMENT,
    name               VARCHAR(100) NOT NULL,
    base_url           VARCHAR(255) NOT NULL,
    resource_path      VARCHAR(255) NOT NULL,
    external_key_field VARCHAR(255) NOT NULL,
    interval_minutes   INT          NOT NULL,
    active             BOOLEAN      NOT NULL,
    last_sync_at       DATETIME(6)  NULL,
    PRIMARY KEY (id)
);

CREATE TABLE field_mapping (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    connection_id  BIGINT       NOT NULL,
    external_field VARCHAR(255) NOT NULL,
    local_field    VARCHAR(50)  NOT NULL,
    transform      VARCHAR(20)  NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_mapping_local_field (connection_id, local_field),
    CONSTRAINT fk_mapping_connection FOREIGN KEY (connection_id)
        REFERENCES connection (id) ON DELETE CASCADE
);

CREATE TABLE synced_record (
    id            BIGINT         NOT NULL AUTO_INCREMENT,
    connection_id BIGINT         NOT NULL,
    -- utf8mb4_bin: the partner IDs E12 and e12 are two different records
    external_id   VARCHAR(191)   CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
    name          VARCHAR(255)   NULL,
    email         VARCHAR(255)   NULL,
    city          VARCHAR(255)   NULL,
    company       VARCHAR(255)   NULL,
    amount        DECIMAL(19, 4) NULL,
    joined_on     DATE           NULL,
    updated_at    DATETIME(6)    NOT NULL,
    PRIMARY KEY (id),
    -- Stops duplicates, even when the same job runs twice
    UNIQUE KEY uk_record_external_id (connection_id, external_id),
    CONSTRAINT fk_record_connection FOREIGN KEY (connection_id)
        REFERENCES connection (id) ON DELETE CASCADE
);

CREATE TABLE sync_run (
    id               BIGINT        NOT NULL AUTO_INCREMENT,
    connection_id    BIGINT        NOT NULL,
    -- "trigger" is a reserved word in MySQL
    trigger_type     VARCHAR(20)   NOT NULL,
    status           VARCHAR(20)   NOT NULL,
    fetched          INT           NOT NULL DEFAULT 0,
    created          INT           NOT NULL DEFAULT 0,
    updated          INT           NOT NULL DEFAULT 0,
    unchanged        INT           NOT NULL DEFAULT 0,
    failed           INT           NOT NULL DEFAULT 0,
    last_error       VARCHAR(1000) NULL,
    started_at       DATETIME(6)   NOT NULL,
    finished_at      DATETIME(6)   NULL,
    last_page        INT           NOT NULL DEFAULT 0,
    attempt          INT           NOT NULL DEFAULT 0,
    last_progress_at DATETIME(6)   NOT NULL,
    job_seq          INT           NOT NULL DEFAULT 1,
    PRIMARY KEY (id),
    KEY idx_run_started (started_at),
    KEY idx_run_connection_started (connection_id, started_at),
    KEY idx_run_status_started (status, started_at),
    KEY idx_run_trigger_started (trigger_type, started_at),
    CONSTRAINT fk_run_connection FOREIGN KEY (connection_id)
        REFERENCES connection (id) ON DELETE CASCADE
);

CREATE TABLE sync_error (
    id          BIGINT        NOT NULL AUTO_INCREMENT,
    run_id      BIGINT        NOT NULL,
    external_id VARCHAR(191)  NULL,
    message     VARCHAR(1000) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_error_run (run_id),
    CONSTRAINT fk_error_run FOREIGN KEY (run_id)
        REFERENCES sync_run (id) ON DELETE CASCADE
);
