CREATE TABLE tenant_info (
    id BIGINT NOT NULL AUTO_INCREMENT,
    namespace_id BIGINT NOT NULL,
    name VARCHAR(128) NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    session_version BIGINT NOT NULL DEFAULT 0,
    version BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_tenant_namespace_id (namespace_id, id),
    CONSTRAINT fk_tenant_namespace FOREIGN KEY (namespace_id) REFERENCES iam_namespace (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

ALTER TABLE iam_user ADD COLUMN owner_tenant_id BIGINT;
ALTER TABLE iam_user ADD CONSTRAINT uk_user_namespace_id UNIQUE (namespace_id, id);
ALTER TABLE iam_user ADD CONSTRAINT fk_user_owner
    FOREIGN KEY (namespace_id, owner_tenant_id) REFERENCES tenant_info (namespace_id, id);

CREATE TABLE tenant_member (
    id BIGINT NOT NULL AUTO_INCREMENT,
    namespace_id BIGINT NOT NULL,
    tenant_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    session_version BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_tenant_member (tenant_id, user_id),
    CONSTRAINT fk_member_tenant FOREIGN KEY (namespace_id, tenant_id)
        REFERENCES tenant_info (namespace_id, id),
    CONSTRAINT fk_member_user FOREIGN KEY (namespace_id, user_id)
        REFERENCES iam_user (namespace_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE tenant_platform_role_grant (
    member_id BIGINT NOT NULL,
    role_code VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    PRIMARY KEY (member_id, role_code),
    CONSTRAINT fk_tenant_role_member FOREIGN KEY (member_id) REFERENCES tenant_member (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
