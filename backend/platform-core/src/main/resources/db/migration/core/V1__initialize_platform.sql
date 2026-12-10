CREATE TABLE biz_domain (
    id BIGINT NOT NULL AUTO_INCREMENT,
    code VARCHAR(48) NOT NULL,
    name VARCHAR(128) NOT NULL,
    description VARCHAR(512) NOT NULL DEFAULT '',
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    version BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_biz_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE iam_namespace (
    id BIGINT NOT NULL AUTO_INCREMENT,
    biz_id BIGINT,
    is_primary BOOLEAN NOT NULL DEFAULT FALSE,
    has_business BOOLEAN GENERATED ALWAYS AS (biz_id IS NOT NULL) STORED,
    PRIMARY KEY (id),
    UNIQUE KEY uk_namespace_biz_id (biz_id, id),
    UNIQUE KEY uk_namespace_scope (id, has_business),
    UNIQUE KEY uk_primary_namespace ((CASE WHEN is_primary THEN biz_id END)),
    CONSTRAINT chk_primary_business CHECK (NOT is_primary OR biz_id IS NOT NULL),
    CONSTRAINT fk_namespace_biz FOREIGN KEY (biz_id) REFERENCES biz_domain (id),
    -- MySQL permits multiple NULLs in a unique key. Only Core occupies this slot.
    UNIQUE KEY uk_namespace_core ((CASE WHEN biz_id IS NULL THEN 1 END))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE platform_entry (
    id BIGINT NOT NULL AUTO_INCREMENT,
    namespace_id BIGINT NOT NULL,
    -- Core uses the deployment's davidia.global-host.
    host VARCHAR(253),
    PRIMARY KEY (id),
    UNIQUE KEY uk_entry_namespace (namespace_id),
    UNIQUE KEY uk_entry_host (host),
    CONSTRAINT fk_entry_namespace FOREIGN KEY (namespace_id) REFERENCES iam_namespace (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE iam_user (
    id BIGINT NOT NULL AUTO_INCREMENT,
    username VARCHAR(64),
    password_hash VARCHAR(255),
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    session_version BIGINT NOT NULL DEFAULT 0,
    namespace_id BIGINT NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_namespace_id (namespace_id, id),
    UNIQUE KEY uk_namespace_username (namespace_id, username),
    CONSTRAINT fk_user_namespace FOREIGN KEY (namespace_id) REFERENCES iam_namespace (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE platform_role_grant (
    user_id BIGINT NOT NULL,
    role_code VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    PRIMARY KEY (user_id, role_code),
    CONSTRAINT fk_grant_user FOREIGN KEY (user_id) REFERENCES iam_user (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE tenant_info (
    id BIGINT NOT NULL AUTO_INCREMENT,
    name VARCHAR(128) NOT NULL,
    namespace_id BIGINT NOT NULL,
    requires_business BOOLEAN GENERATED ALWAYS AS (TRUE) STORED,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    version BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_tenant_namespace_id (namespace_id, id),
    CONSTRAINT fk_tenant_namespace FOREIGN KEY (namespace_id, requires_business)
        REFERENCES iam_namespace (id, has_business)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE tenant_member (
    id BIGINT NOT NULL AUTO_INCREMENT,
    namespace_id BIGINT NOT NULL,
    tenant_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    PRIMARY KEY (id),
    UNIQUE KEY uk_tenant_member_tenant_user (tenant_id, user_id),
    KEY idx_tenant_member_user (user_id),
    CONSTRAINT fk_member_namespace_tenant FOREIGN KEY (namespace_id, tenant_id)
        REFERENCES tenant_info (namespace_id, id),
    CONSTRAINT fk_member_namespace_user FOREIGN KEY (namespace_id, user_id)
        REFERENCES iam_user (namespace_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO iam_namespace (biz_id) VALUES (NULL);

INSERT INTO platform_entry (namespace_id)
SELECT id FROM iam_namespace WHERE biz_id IS NULL;

INSERT INTO iam_user (namespace_id, username)
SELECT id, 'admin' FROM iam_namespace WHERE biz_id IS NULL;

INSERT INTO platform_role_grant (user_id, role_code)
SELECT u.id, 'GLOBAL_ADMIN' FROM iam_user u
JOIN iam_namespace n ON n.id = u.namespace_id
WHERE n.biz_id IS NULL AND u.username = 'admin';
