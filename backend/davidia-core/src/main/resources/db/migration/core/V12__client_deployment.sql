CREATE TABLE client_deployment (
    id BIGINT NOT NULL AUTO_INCREMENT,
    biz_id BIGINT NOT NULL,
    deployment_key CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    client_slug VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    platform VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    name VARCHAR(128) NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    version BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_deployment_key (deployment_key),
    UNIQUE KEY uk_deployment_name (biz_id, client_slug, platform, name),
    CONSTRAINT fk_deployment_biz FOREIGN KEY (biz_id) REFERENCES biz_domain (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE client_deployment_tenant (
    deployment_id BIGINT NOT NULL,
    tenant_id BIGINT NOT NULL,
    PRIMARY KEY (deployment_id, tenant_id),
    CONSTRAINT fk_coverage_deployment FOREIGN KEY (deployment_id) REFERENCES client_deployment (id),
    CONSTRAINT fk_coverage_tenant FOREIGN KEY (tenant_id) REFERENCES tenant_info (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE wechat_credential (
    deployment_id BIGINT NOT NULL,
    app_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    app_secret VARBINARY(512) NOT NULL,
    PRIMARY KEY (deployment_id),
    UNIQUE KEY uk_wechat_app_id (app_id),
    CONSTRAINT fk_credential_deployment FOREIGN KEY (deployment_id) REFERENCES client_deployment (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
