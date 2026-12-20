CREATE TABLE example_record (
    id BIGINT NOT NULL AUTO_INCREMENT,
    biz_id BIGINT NOT NULL,
    tenant_id BIGINT NOT NULL,
    title VARCHAR(128) NOT NULL,
    artist VARCHAR(128) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_example_record_scope (biz_id, tenant_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
