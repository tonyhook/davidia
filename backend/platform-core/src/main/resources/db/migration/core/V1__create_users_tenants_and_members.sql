CREATE TABLE iam_user (
    id BIGINT NOT NULL AUTO_INCREMENT,
    primary_phone VARCHAR(32),
    is_super_admin BOOLEAN NOT NULL DEFAULT FALSE,
    PRIMARY KEY (id),
    UNIQUE KEY uk_iam_user_primary_phone (primary_phone)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE tenant_info (
    id BIGINT NOT NULL AUTO_INCREMENT,
    name VARCHAR(128) NOT NULL,
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE tenant_member (
    id BIGINT NOT NULL AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_tenant_member_tenant_user (tenant_id, user_id),
    KEY idx_tenant_member_user (user_id),
    CONSTRAINT fk_tenant_member_tenant FOREIGN KEY (tenant_id) REFERENCES tenant_info (id),
    CONSTRAINT fk_tenant_member_user FOREIGN KEY (user_id) REFERENCES iam_user (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
