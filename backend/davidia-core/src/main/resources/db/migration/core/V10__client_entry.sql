CREATE TABLE client_entry (
    id BIGINT NOT NULL AUTO_INCREMENT,
    biz_id BIGINT NOT NULL,
    host VARCHAR(253) NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    version BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_client_entry_host (host),
    CONSTRAINT fk_client_entry_biz FOREIGN KEY (biz_id) REFERENCES biz_domain (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
