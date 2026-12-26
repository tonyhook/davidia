CREATE TABLE biz_visual_job (
    biz_id BIGINT NOT NULL PRIMARY KEY,
    claim CHAR(36) NOT NULL,
    state VARCHAR(16) NOT NULL,
    started_at BIGINT NOT NULL,
    CONSTRAINT fk_visual_job_domain FOREIGN KEY (biz_id) REFERENCES biz_domain(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
