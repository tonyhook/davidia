CREATE TABLE biz_package (
    id BIGINT NOT NULL AUTO_INCREMENT,
    biz_id BIGINT NOT NULL,
    name VARCHAR(128) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_package_name (biz_id, name),
    CONSTRAINT fk_package_biz FOREIGN KEY (biz_id) REFERENCES biz_domain (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE biz_package_permission (
    package_id BIGINT NOT NULL,
    permission_key VARCHAR(255) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    PRIMARY KEY (package_id, permission_key),
    CONSTRAINT fk_package_permission FOREIGN KEY (package_id) REFERENCES biz_package (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE tenant_package (
    tenant_id BIGINT NOT NULL,
    package_id BIGINT NOT NULL,
    PRIMARY KEY (tenant_id, package_id),
    CONSTRAINT fk_package_tenant FOREIGN KEY (tenant_id) REFERENCES tenant_info (id),
    CONSTRAINT fk_tenant_package FOREIGN KEY (package_id) REFERENCES biz_package (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
