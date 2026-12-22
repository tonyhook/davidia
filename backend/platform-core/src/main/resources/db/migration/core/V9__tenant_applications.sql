CREATE TABLE tenant_app (
    id BIGINT NOT NULL AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL,
    name VARCHAR(128) NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    session_version BIGINT NOT NULL DEFAULT 0,
    version BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_app_tenant_name (tenant_id, name),
    CONSTRAINT fk_app_tenant FOREIGN KEY (tenant_id) REFERENCES tenant_info (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE app_client (
    id BIGINT NOT NULL AUTO_INCREMENT,
    app_id BIGINT NOT NULL,
    name VARCHAR(128) NOT NULL,
    client_type VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    session_version BIGINT NOT NULL DEFAULT 0,
    version BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_client_app_type_name (app_id, client_type, name),
    CONSTRAINT fk_client_app FOREIGN KEY (app_id) REFERENCES tenant_app (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE wechat_client (
    client_id BIGINT NOT NULL,
    wechat_app_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    app_secret VARBINARY(512) NOT NULL,
    PRIMARY KEY (client_id),
    UNIQUE KEY uk_wechat_app_id (wechat_app_id),
    CONSTRAINT fk_wechat_client FOREIGN KEY (client_id) REFERENCES app_client (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
